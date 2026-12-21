package id.dagara.app.ui.keuangan.shared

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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.runtime.Immutable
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
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.statussinkron.SyncObstacleKind
import id.dagara.app.ui.statussinkron.syncButtonObstacle
import id.dagara.app.ui.theme.DagaraColorTokens
import java.math.BigDecimal
import java.time.LocalDate

@Composable
internal fun TagihanSummaryRow(
    count: Int,
    partyUnit: String,
    totalRemaining: Long,
    sortLabel: String,
    gutter: Dp,
    colors: DagaraColorTokens,
    summaryTestTag: String,
    sortTestTag: String,
    onToggleSort: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = gutter + 4.dp, end = gutter + 4.dp, bottom = 8.dp)
            .testTag(summaryTestTag),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "$count $partyUnit · ${formatRupiahFull(totalRemaining)}",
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
                .testTag(sortTestTag),
        )
    }
}

@Composable
internal fun TagihanPartyRow(
    model: TagihanPartyRowModel,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    testTag: String,
    onClick: () -> Unit,
) {
    val badgeColor = when (model.badge.tone) {
        TagihanDueTone.RED -> colors.merah
        TagihanDueTone.AMBER -> colors.kuning
        TagihanDueTone.OK -> colors.hijau
        TagihanDueTone.MUTED -> colors.teksKedua
    }
    val subtitle = if (model.totalRemaining > BigDecimal.ZERO) {
        "${model.unpaidCount} nota belum lunas"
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
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = model.name,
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
                text = formatRupiahFull(model.totalRemaining.toLong().coerceAtLeast(0L)),
                style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks, tabularNumbers = true),
                maxLines = 1,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = model.badge.text,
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
internal fun TagihanPaymentRow(
    model: TagihanPaymentRowModel,
    today: LocalDate,
    isTablet: Boolean,
    showPartyName: Boolean,
    colors: DagaraColorTokens,
    testTag: String,
    onClick: () -> Unit,
) {
    val dt = parseLocalDateTime(model.paidAt)
    val payDate = dt?.toLocalDate()
    val isToday = payDate == today
    val timeText = formatTimeDot(model.paidAt)
    val subtitle = if (showPartyName) {
        buildString {
            append(model.methodLabel)
            append(" · ")
            if (isToday) append("Hari ini, ")
            append(timeText)
            if (model.allocationCount > 1) append(" · ${model.allocationCount} nota")
        }
    } else {
        "$timeText · ${if (model.allocationCount > 1) "${model.allocationCount} nota" else "1 nota"}"
    }
    val (statusLabel, showDot, statusColor) = when {
        model.isReversed -> Triple("Dibatalkan", false, colors.teksKedua)
        model.isPaidFull -> Triple("Lunas", false, colors.teksKedua)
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
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        KeuanganDateTile(
            date = payDate,
            today = today,
            isMuted = model.isReversed,
            colors = colors,
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .alpha(if (model.isReversed) 0.7f else 1f),
        ) {
            Text(
                text = if (showPartyName) model.partyName else model.methodLabel,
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
                text = formatRupiahFull(model.amount),
                style = keuanganTextStyle(
                    15.sp,
                    22.sp,
                    if (model.isReversed) FontWeight.Medium else FontWeight.SemiBold,
                    if (model.isReversed) colors.teksKedua else colors.teks,
                    tabularNumbers = true,
                ).copy(
                    textDecoration = if (model.isReversed) TextDecoration.LineThrough else TextDecoration.None,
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
internal fun TagihanInvoiceRow(
    model: TagihanInvoiceRowModel,
    today: LocalDate,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    testTag: String,
    onClick: () -> Unit,
) {
    val debtDate = parseLocalDate(model.debtDate) ?: parseLocalDate(model.createdAt)
    val dueDate = parseLocalDate(model.dueDate)
    val title = dueDate?.let { "Tempo ${formatDateShort(it)}" } ?: "Tanpa jatuh tempo"
    val subtitle = if (model.paidAmount > 0L) {
        "Sudah dicicil sebagian"
    } else {
        model.displayNumber
    }
    val badgeColor = when (model.badge.tone) {
        TagihanDueTone.RED -> colors.merah
        TagihanDueTone.AMBER -> colors.kuning
        TagihanDueTone.OK -> colors.hijau
        TagihanDueTone.MUTED -> colors.teksKedua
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
            .padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        KeuanganDateTile(date = debtDate, today = today, colors = colors)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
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
                text = formatRupiahFull(model.remainingAmount.coerceAtLeast(0L)),
                style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks, tabularNumbers = true),
                maxLines = 1,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (model.badge.showDot) {
                    Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(badgeColor))
                }
                Text(
                    text = model.badge.text,
                    style = keuanganTextStyle(
                        13.sp,
                        18.sp,
                        if (model.badge.showDot) FontWeight.SemiBold else FontWeight.Medium,
                        badgeColor,
                    ),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
internal fun TagihanPartyHeader(
    name: String,
    subtitle: String,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(colors.disentuh),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = nameInitials(name),
                style = keuanganTextStyle(14.sp, 20.sp, FontWeight.Bold, colors.teks),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = name,
                style = keuanganTextStyle(17.sp, 24.sp, FontWeight.Bold, colors.teks),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                maxLines = 1,
            )
        }
    }
}

@Composable
internal fun TagihanBalanceHeroCard(
    debtLabel: String,
    unpaidCount: Int,
    totalRemaining: Long,
    totalPaid: Long,
    overdueCount: Int,
    overdueAmount: Long,
    colors: DagaraColorTokens,
    testTag: String,
) {
    Surface(
        color = colors.permukaan,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, colors.garis),
        modifier = Modifier.fillMaxWidth().testTag(testTag),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Sisa $debtLabel",
                    style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                )
                Text(
                    text = "$unpaidCount nota belum lunas",
                    style = keuanganTextStyle(13.sp, 18.sp, FontWeight.Medium, colors.teksKedua),
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = formatRupiahFull(totalRemaining),
                style = keuanganTextStyle(
                    28.sp,
                    36.sp,
                    FontWeight.Bold,
                    colors.teks,
                    letterSpacing = (-0.01).em,
                    tabularNumbers = true,
                ),
            )
            Spacer(modifier = Modifier.height(6.dp))
            when {
                totalRemaining <= 0L -> Text(
                    text = "Semua nota sudah lunas",
                    style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                )
                overdueCount > 0 -> Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(colors.merah))
                    Text(
                        text = "${formatRupiahFull(overdueAmount)} lewat tempo · $overdueCount nota",
                        style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.merah),
                    )
                }
                else -> Text(
                    text = "Belum ada yang lewat tempo",
                    style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                )
            }
            if (totalPaid > 0L) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Sudah dicicil ${formatRupiahFull(totalPaid)}",
                    style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                )
            }
        }
    }
}

@Composable
internal fun TagihanDetailSegmentBar(
    segments: List<Pair<TagihanDetailSegment, String>>,
    activeSegment: TagihanDetailSegment,
    colors: DagaraColorTokens,
    testTagPrefix: String,
    onSelect: (TagihanDetailSegment) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.disentuh)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        segments.forEach { (seg, label) ->
            val active = activeSegment == seg
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (active) colors.permukaan else Color.Transparent)
                    .clickable(role = Role.Tab) { onSelect(seg) }
                    .semantics {
                        role = Role.Tab
                        this.selected = active
                    }
                    .testTag("$testTagPrefix-${seg.name}"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = keuanganTextStyle(
                        14.sp,
                        20.sp,
                        FontWeight.SemiBold,
                        if (active) colors.teks else colors.teksKedua,
                    ),
                    maxLines = 1,
                )
            }
        }
    }
}

@Immutable
internal data class KeuanganTabletMoreItem(
    val label: String,
    val icon: ImageVector,
    val testTag: String,
    val onClick: () -> Unit,
)

@Composable
internal fun KeuanganTabletHeaderActions(
    primaryLabel: String,
    primaryIcon: ImageVector,
    primaryTestTag: String,
    moreItems: List<KeuanganTabletMoreItem>,
    moreMenuExpanded: Boolean,
    moreButtonTestTag: String,
    colors: DagaraColorTokens,
    onPrimaryClick: () -> Unit,
    onToggleMoreMenu: () -> Unit,
    onDismissMoreMenu: () -> Unit,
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
                    onClick = onPrimaryClick,
                )
                .padding(start = 12.dp, end = 16.dp)
                .testTag(primaryTestTag),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = primaryIcon,
                contentDescription = null,
                tint = colors.teksTombolHijau,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = primaryLabel,
                style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teksTombolHijau),
                maxLines = 1,
            )
        }
        if (moreItems.isNotEmpty()) {
            Box {
                HeaderIconButton(
                    icon = KeuanganIcons.Dots,
                    description = "Lainnya",
                    tint = colors.teks,
                    colors = colors,
                    onClick = onToggleMoreMenu,
                    testTag = moreButtonTestTag,
                )
                DropdownMenu(
                    expanded = moreMenuExpanded,
                    onDismissRequest = onDismissMoreMenu,
                    containerColor = colors.permukaan,
                ) {
                    moreItems.forEach { item ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    item.label,
                                    style = keuanganTextStyle(15.sp, 22.sp, FontWeight.Medium, colors.teks),
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    item.icon,
                                    contentDescription = null,
                                    tint = colors.teksKedua,
                                    modifier = Modifier.size(20.dp),
                                )
                            },
                            onClick = {
                                onDismissMoreMenu()
                                item.onClick()
                            },
                            modifier = Modifier.testTag(item.testTag),
                        )
                    }
                }
            }
        }
    }
}

@Immutable
internal data class KeuanganSpeedDialOption(
    val label: String,
    val icon: ImageVector,
    val testTag: String,
    val onClick: () -> Unit,
)

@Composable
internal fun KeuanganSpeedDialFab(
    options: List<KeuanganSpeedDialOption>,
    singleActionIcon: ImageVector,
    fabContentDescription: String,
    expanded: Boolean,
    bottomPadding: Dp,
    reduceMotion: Boolean,
    colors: DagaraColorTokens,
    fabTestTag: String,
    scrimTestTag: String,
    onToggle: () -> Unit,
    onSingleAction: () -> Unit,
) {
    val hasSpeedDial = options.isNotEmpty()
    val rotation by animateFloatAsState(
        targetValue = if (expanded && hasSpeedDial) 45f else 0f,
        animationSpec = tween(if (reduceMotion) 0 else 180),
        label = "keuangan_fab_rot",
    )

    Box(modifier = Modifier.fillMaxSize()) {
        if (expanded && hasSpeedDial) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.lapisanGelap)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onToggle,
                    )
                    .testTag(scrimTestTag),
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
                visible = expanded && hasSpeedDial,
                enter = fadeIn(tween(if (reduceMotion) 0 else 150)) +
                    slideInVertically(tween(if (reduceMotion) 0 else 180)) { it / 2 },
                exit = fadeOut(tween(if (reduceMotion) 0 else 120)) +
                    slideOutVertically(tween(if (reduceMotion) 0 else 120)) { it / 2 },
            ) {
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    options.forEach { option ->
                        SpeedDialPill(
                            label = option.label,
                            icon = option.icon,
                            colors = colors,
                            testTag = option.testTag,
                            onClick = option.onClick,
                        )
                    }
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
                        onClick = { if (hasSpeedDial) onToggle() else onSingleAction() },
                    )
                    .semantics { contentDescription = fabContentDescription }
                    .testTag(fabTestTag),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (hasSpeedDial) KeuanganIcons.Plus else singleActionIcon,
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
