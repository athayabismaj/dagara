package id.dagara.app.ui.kasharian.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.CashExpense
import id.dagara.app.data.model.CashSession
import id.dagara.app.ui.kasharian.ShiftStatusTone
import id.dagara.app.ui.kasharian.displayCashAmount
import id.dagara.app.ui.kasharian.formatDateShort
import id.dagara.app.ui.kasharian.formatTimeDot
import id.dagara.app.ui.kasharian.isOpenShift
import id.dagara.app.ui.kasharian.parseLocalDateTime
import id.dagara.app.ui.kasharian.shiftShortNumber
import id.dagara.app.ui.kasharian.shiftStatusBadge
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.theme.DagaraColorTokens
import java.time.LocalDate

@Composable
internal fun ShiftRow(
    session: CashSession,
    grouped: Boolean,
    today: LocalDate,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
) {
    val shiftNo = shiftShortNumber(session)
    val openDate = parseLocalDateTime(session.openedAt)?.toLocalDate()
    val datePrefix = when {
        grouped || openDate == null -> ""
        openDate == today -> "Hari ini, "
        else -> "${formatDateShort(openDate)}, "
    }
    val subtitle = if (session.isOpenShift()) {
        "Shift $shiftNo · ${datePrefix}sejak ${formatTimeDot(session.openedAt)}"
    } else {
        "Shift $shiftNo · $datePrefix${formatTimeDot(session.openedAt)}–${formatTimeDot(session.closedAt)}"
    }
    val (statusLabel, showDot, tone) = shiftStatusBadge(session)
    val statusColor = when (tone) {
        ShiftStatusTone.OK -> colors.hijau
        ShiftStatusTone.NEUTRAL -> colors.teksKedua
        ShiftStatusTone.RED -> colors.merah
        ShiftStatusTone.AMBER -> colors.kuning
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
            .testTag("shift-row-${session.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = session.userName ?: "Kasir",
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
                text = formatRupiahFull(session.displayCashAmount()),
                style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks, tabularNumbers = true),
                maxLines = 1,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (showDot) {
                    Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(statusColor))
                }
                Text(
                    text = statusLabel,
                    style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, statusColor),
                    maxLines = 1,
                )
            }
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
internal fun ExpenseRow(
    expense: CashExpense,
    grouped: Boolean,
    today: LocalDate,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
) {
    val category = expense.category?.takeIf(String::isNotBlank) ?: "Pengeluaran"
    val expDate = parseLocalDateTime(expense.createdAt)?.toLocalDate()
    val dateMid = when {
        grouped || expDate == null -> ""
        expDate == today -> " · Hari ini"
        else -> " · ${formatDateShort(expDate)}"
    }
    val subtitle = "$category$dateMid · ${expense.userName ?: "-"}"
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
            .testTag("expense-row-${expense.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = expense.description,
                style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks),
                maxLines = 2,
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
                text = formatRupiahFull(expense.amount.toLong()),
                style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks, tabularNumbers = true),
                maxLines = 1,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = formatTimeDot(expense.createdAt),
                style = keuanganTextStyle(13.sp, 18.sp, FontWeight.Normal, colors.teksKedua, tabularNumbers = true),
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ActiveFilterChipsRow(
    chips: List<Pair<String, String>>,
    gutter: Dp,
    colors: DagaraColorTokens,
    onRemove: (String) -> Unit,
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = gutter),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        chips.forEach { (key, label) ->
            Row(
                modifier = Modifier
                    .height(36.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(colors.permukaan)
                    .border(1.dp, colors.tautan, RoundedCornerShape(18.dp))
                    .clickable(role = Role.Button) { onRemove(key) }
                    .semantics { contentDescription = "Hapus filter $label" }
                    .padding(start = 12.dp, end = 8.dp)
                    .testTag("active-chip-$key"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = label,
                    style = keuanganTextStyle(14.sp, 20.sp, FontWeight.SemiBold, colors.tautan),
                    maxLines = 1,
                )
                Icon(
                    imageVector = KeuanganIcons.Close,
                    contentDescription = null,
                    tint = colors.tautan,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
internal fun SummaryOneRow(
    leftLabel: String,
    leftSub: String,
    rightAmount: String,
    rightSub: String,
    gutter: Dp,
    colors: DagaraColorTokens,
    testTag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = gutter + 4.dp)
            .testTag(testTag),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
            Text(leftLabel, style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks))
            Text(leftSub, style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua))
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                rightAmount,
                style = keuanganTextStyle(22.sp, 28.sp, FontWeight.Bold, colors.teks, tabularNumbers = true),
                maxLines = 1,
            )
            Text(rightSub, style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua), maxLines = 1)
        }
    }
}

@Composable
internal fun DayGroupStickyHeader(
    label: String,
    trailing: String,
    gutter: Dp,
    colors: DagaraColorTokens,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.latar)
            .padding(start = gutter + 4.dp, end = gutter + 4.dp, top = 10.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teksKedua))
        Text(trailing, style = keuanganTextStyle(13.sp, 18.sp, FontWeight.Normal, colors.teksKedua, tabularNumbers = true))
    }
}

@Composable
internal fun ListCard(
    colors: DagaraColorTokens,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        color = colors.permukaan,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, colors.garis),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(content = content)
    }
}

@Composable
internal fun SkeletonCard(
    count: Int,
    gutter: Dp,
    colors: DagaraColorTokens,
    reduceMotion: Boolean,
) {
    val alpha = if (reduceMotion) 1f else {
        val transition = rememberInfiniteTransition(label = "kas_harian_skeleton")
        val p by transition.animateFloat(
            initialValue = 1f,
            targetValue = 0.45f,
            animationSpec = infiniteRepeatable(tween(1200), RepeatMode.Reverse),
            label = "kas_harian_skeleton_alpha",
        )
        p
    }
    Box(modifier = Modifier.padding(horizontal = gutter)) {
        ListCard(colors = colors) {
            repeat(count) { idx ->
                if (idx > 0) HorizontalDivider(thickness = 1.dp, color = colors.garis)
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 68.dp).padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier.fillMaxWidth(0.55f).height(14.dp).alpha(alpha)
                                .clip(RoundedCornerShape(7.dp)).background(colors.kerangkaMemuat)
                        )
                        Box(
                            modifier = Modifier.fillMaxWidth(0.35f).height(12.dp).alpha(alpha)
                                .clip(RoundedCornerShape(7.dp)).background(colors.kerangkaMemuat)
                        )
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Box(
                        modifier = Modifier.width(72.dp).height(14.dp).alpha(alpha)
                            .clip(RoundedCornerShape(7.dp)).background(colors.kerangkaMemuat)
                    )
                }
            }
        }
    }
}

@Composable
internal fun EmptyStateBlock(
    icon: ImageVector,
    title: String,
    message: String,
    actionLabel: String?,
    onAction: (() -> Unit)?,
    colors: DagaraColorTokens,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 40.dp, bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)).background(colors.disentuh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = colors.teksKedua, modifier = Modifier.size(28.dp))
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = title,
            style = keuanganTextStyle(17.sp, 24.sp, FontWeight.Bold, colors.teks),
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics {
                heading()
                liveRegion = LiveRegionMode.Polite
            },
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = message,
            style = keuanganTextStyle(14.sp, 20.sp, color = colors.teksKedua),
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 300.dp),
        )
        if (!actionLabel.isNullOrBlank() && onAction != null) {
            Spacer(modifier = Modifier.height(20.dp))
            Box(
                modifier = Modifier
                    .height(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, colors.garisHeader, RoundedCornerShape(10.dp))
                    .clickable(role = Role.Button, onClick = onAction)
                    .padding(horizontal = 16.dp)
                    .testTag("kas-harian-empty-action"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = actionLabel,
                    style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.tautan),
                )
            }
        }
    }
}
