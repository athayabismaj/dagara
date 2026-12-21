package id.dagara.app.ui.piutang.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.CustomerReceivableSummary
import id.dagara.app.data.model.ReceivablePaymentHistory
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.keuangan.shared.HeaderIconButton
import id.dagara.app.ui.keuangan.shared.KeuanganDateTile
import id.dagara.app.ui.keuangan.shared.formatTimeDot
import id.dagara.app.ui.keuangan.shared.parseLocalDateTime
import id.dagara.app.ui.piutang.PiutangDueTone
import id.dagara.app.ui.piutang.customerDueBadge
import id.dagara.app.ui.piutang.paymentIsPaidFull
import id.dagara.app.ui.piutang.paymentMethodDisplay
import id.dagara.app.ui.statussinkron.SyncObstacleKind
import id.dagara.app.ui.statussinkron.syncButtonObstacle
import id.dagara.app.ui.theme.DagaraColorTokens
import java.math.BigDecimal
import java.time.LocalDate

@Composable
internal fun PiutangTagihanSummaryRow(
    count: Int,
    totalRemaining: Long,
    sortLabel: String,
    gutter: Dp,
    colors: DagaraColorTokens,
    onToggleSort: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = gutter + 4.dp, end = gutter + 4.dp, bottom = 8.dp)
            .testTag("piutang-tagihan-summary"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "$count pelanggan · ${formatRupiahFull(totalRemaining)}",
            style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teks, tabularNumbers = true),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = sortLabel,
            style = keuanganTextStyle(13.sp, 18.sp, FontWeight.Medium, colors.teksKedua),
            maxLines = 1,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable(role = Role.Button, onClick = onToggleSort)
                .padding(horizontal = 4.dp, vertical = 2.dp)
                .testTag("piutang-sort-toggle"),
        )
    }
}

@Composable
internal fun PiutangCustomerRow(
    summary: CustomerReceivableSummary,
    today: LocalDate,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
) {
    val badge = customerDueBadge(summary, today)
    val badgeColor = when (badge.tone) {
        PiutangDueTone.RED -> colors.merah
        PiutangDueTone.AMBER -> colors.kuning
        PiutangDueTone.OK -> colors.hijau
        PiutangDueTone.MUTED -> colors.teksKedua
    }
    val subtitle = if (summary.totalRemaining > BigDecimal.ZERO) {
        "${summary.unpaidCount} nota belum lunas"
    } else {
        "Semua nota lunas"
    }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .background(if (pressed) colors.disentuh else Color.Transparent)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(
                start = if (isTablet) 20.dp else 16.dp,
                end = if (isTablet) 16.dp else 12.dp,
                top = 12.dp,
                bottom = 12.dp,
            )
            .testTag("piutang-customer-row-${summary.customerId}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = summary.customerName,
                style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = formatRupiahFull(summary.totalRemaining.toLong().coerceAtLeast(0L)),
                style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks, tabularNumbers = true),
                maxLines = 1,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = badge.text,
                style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, badgeColor),
                maxLines = 1,
            )
        }
        Icon(
            imageVector = KeuanganIcons.ChevronRight,
            contentDescription = null,
            tint = colors.teksKedua,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
internal fun PiutangPaymentRow(
    payment: ReceivablePaymentHistory,
    today: LocalDate,
    isTablet: Boolean,
    showCustomerName: Boolean,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
) {
    val dt = parseLocalDateTime(payment.paidAt)
    val payDate = dt?.toLocalDate()
    val isToday = payDate == today
    val methodLabel = paymentMethodDisplay(payment.method)
    val batchCount = if (payment.isBatch && payment.allocationCount > 1) {
        payment.allocationCount
    } else {
        payment.allocationCount
    }
    val timeText = formatTimeDot(payment.paidAt)
    val subtitle = if (showCustomerName) {
        buildString {
            append(methodLabel)
            append(" · ")
            if (isToday) append("Hari ini, ")
            append(timeText)
            if (batchCount > 1) append(" · $batchCount nota")
        }
    } else {
        "$timeText · ${if (batchCount > 1) "$batchCount nota" else "1 nota"}"
    }
    val isPaidFull = paymentIsPaidFull(payment)
    val (statusLabel, showDot, statusColor) = when {
        payment.isReversed -> Triple("Dibatalkan", false, colors.teksKedua)
        isPaidFull -> Triple("Lunas", false, colors.teksKedua)
        else -> Triple("Sebagian", true, colors.kuning)
    }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .background(if (pressed) colors.disentuh else Color.Transparent)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(
                horizontal = if (isTablet) 20.dp else 16.dp,
                vertical = 12.dp,
            )
            .testTag("piutang-payment-row-${payment.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        KeuanganDateTile(
            date = payDate,
            today = today,
            isMuted = payment.isReversed,
            colors = colors,
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .alpha(if (payment.isReversed) 0.7f else 1f),
        ) {
            Text(
                text = if (showCustomerName) payment.customerName else methodLabel,
                style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = formatRupiahFull(payment.amount.toLong()),
                style = keuanganTextStyle(
                    15.sp,
                    22.sp,
                    if (payment.isReversed) FontWeight.Medium else FontWeight.SemiBold,
                    if (payment.isReversed) colors.teksKedua else colors.teks,
                    tabularNumbers = true,
                ).copy(
                    textDecoration = if (payment.isReversed) TextDecoration.LineThrough else TextDecoration.None,
                ),
                maxLines = 1,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (showDot) {
                    Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(statusColor))
                }
                Text(
                    text = statusLabel,
                    style = keuanganTextStyle(
                        13.sp,
                        18.sp,
                        if (showDot) FontWeight.SemiBold else FontWeight.Medium,
                        statusColor,
                    ),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
internal fun PiutangTabletHeaderActions(
    canManage: Boolean,
    moreMenuExpanded: Boolean,
    colors: DagaraColorTokens,
    onQuickBillClick: () -> Unit,
    onToggleMoreMenu: () -> Unit,
    onDismissMoreMenu: () -> Unit,
    onAdjustmentClick: () -> Unit,
    onOpeningBalanceClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val interactionSource = remember { MutableInteractionSource() }
        val pressed by interactionSource.collectIsPressedAsState()
        Row(
            modifier = Modifier
                .height(44.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (pressed) colors.tombolHijauTekan else colors.tombolHijau)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClick = onQuickBillClick,
                )
                .padding(start = 12.dp, end = 16.dp)
                .testTag("piutang-header-quick-bill"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = KeuanganIcons.Bill,
                contentDescription = null,
                tint = colors.teksTombolHijau,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = "Tagih cepat",
                style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teksTombolHijau),
                maxLines = 1,
            )
        }
        if (canManage) {
            Box {
                HeaderIconButton(
                    icon = KeuanganIcons.Dots,
                    description = "Lainnya",
                    tint = colors.teks,
                    colors = colors,
                    onClick = onToggleMoreMenu,
                    testTag = "piutang-header-more",
                )
                DropdownMenu(
                    expanded = moreMenuExpanded,
                    onDismissRequest = onDismissMoreMenu,
                    containerColor = colors.permukaan,
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                "Penyesuaian",
                                style = keuanganTextStyle(15.sp, 22.sp, FontWeight.Medium, colors.teks),
                            )
                        },
                        leadingIcon = {
                            Icon(
                                KeuanganIcons.Sliders,
                                contentDescription = null,
                                tint = colors.teksKedua,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                        onClick = {
                            onDismissMoreMenu()
                            onAdjustmentClick()
                        },
                        modifier = Modifier.testTag("piutang-menu-adjustment"),
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                "Saldo awal",
                                style = keuanganTextStyle(15.sp, 22.sp, FontWeight.Medium, colors.teks),
                            )
                        },
                        leadingIcon = {
                            Icon(
                                KeuanganIcons.Flag,
                                contentDescription = null,
                                tint = colors.teksKedua,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                        onClick = {
                            onDismissMoreMenu()
                            onOpeningBalanceClick()
                        },
                        modifier = Modifier.testTag("piutang-menu-opening-balance"),
                    )
                }
            }
        }
    }
}

@Composable
internal fun PiutangSpeedDialFab(
    canManage: Boolean,
    expanded: Boolean,
    bottomPadding: Dp,
    reduceMotion: Boolean,
    colors: DagaraColorTokens,
    onToggle: () -> Unit,
    onQuickBill: () -> Unit,
    onAdjustment: () -> Unit,
    onOpeningBalance: () -> Unit,
) {
    val rotation by animateFloatAsState(
        targetValue = if (expanded && canManage) 45f else 0f,
        animationSpec = tween(if (reduceMotion) 0 else 180),
        label = "piutang_fab_rot",
    )

    Box(modifier = Modifier.fillMaxSize()) {
        if (expanded && canManage) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.lapisanGelap)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onToggle,
                    )
                    .testTag("piutang-fab-scrim"),
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = bottomPadding),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AnimatedVisibility(
                visible = expanded && canManage,
                enter = fadeIn(tween(if (reduceMotion) 0 else 150)) +
                    slideInVertically(tween(if (reduceMotion) 0 else 180)) { it / 2 },
                exit = fadeOut(tween(if (reduceMotion) 0 else 120)) +
                    slideOutVertically(tween(if (reduceMotion) 0 else 120)) { it / 2 },
            ) {
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SpeedDialPill(
                        label = "Saldo awal",
                        icon = KeuanganIcons.Flag,
                        colors = colors,
                        testTag = "piutang-fab-opening-balance",
                        onClick = onOpeningBalance,
                    )
                    SpeedDialPill(
                        label = "Penyesuaian",
                        icon = KeuanganIcons.Sliders,
                        colors = colors,
                        testTag = "piutang-fab-adjustment",
                        onClick = onAdjustment,
                    )
                    SpeedDialPill(
                        label = "Tagih cepat",
                        icon = KeuanganIcons.Bill,
                        colors = colors,
                        testTag = "piutang-fab-quick-bill",
                        onClick = onQuickBill,
                    )
                }
            }

            val interactionSource = remember { MutableInteractionSource() }
            val pressed by interactionSource.collectIsPressedAsState()
            Surface(
                color = if (pressed) colors.tombolHijauTekan else colors.tombolHijau,
                shape = CircleShape,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .size(56.dp)
                    .syncButtonObstacle(SyncObstacleKind.FAB)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Button,
                        onClick = { if (canManage) onToggle() else onQuickBill() },
                    )
                    .semantics {
                        contentDescription = if (canManage) {
                            "Tambah: tagih cepat, penyesuaian, saldo awal"
                        } else {
                            "Tagih cepat lewat WhatsApp"
                        }
                    }
                    .testTag("piutang-fab"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (canManage) KeuanganIcons.Plus else KeuanganIcons.Bill,
                        contentDescription = null,
                        tint = colors.teksTombolHijau,
                        modifier = Modifier.size(24.dp).rotate(rotation),
                    )
                }
            }
        }
    }
}

@Composable
private fun SpeedDialPill(
    label: String,
    icon: ImageVector,
    colors: DagaraColorTokens,
    testTag: String,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    Surface(
        color = if (pressed) colors.disentuh else colors.permukaan,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, colors.garis),
        shadowElevation = 6.dp,
        modifier = Modifier
            .height(48.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.tautan,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = label,
                style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks),
                maxLines = 1,
            )
        }
    }
}
