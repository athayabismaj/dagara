package id.dagara.app.ui.laporan.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.keuangan.shared.EmptyStateBlock
import id.dagara.app.ui.keuangan.shared.ListCard
import id.dagara.app.ui.laporan.LaporanBadgeTone
import id.dagara.app.ui.laporan.LaporanComparison
import id.dagara.app.ui.laporan.LaporanPeriodOption
import id.dagara.app.ui.theme.DagaraColorTokens

@Immutable
internal data class LaporanKvRow(
    val label: String,
    val value: String,
    val prefixMuted: String? = null,
    val isTotal: Boolean = false,
    val isZero: Boolean = false,
    val valueColor: Color? = null,
)

@Composable
internal fun LaporanSectionHeader(
    title: String,
    trailing: String = "",
    gutter: Dp,
    colors: DagaraColorTokens,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = gutter + 4.dp, end = gutter + 4.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom,
    ) {
        Text(
            text = title,
            style = keuanganTextStyle(16.sp, 24.sp, FontWeight.Bold, colors.teks),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (trailing.isNotBlank()) {
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = trailing,
                style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                maxLines = 1,
            )
        }
    }
}

@Composable
internal fun LaporanKeyValueCard(
    rows: List<LaporanKvRow>,
    isTablet: Boolean,
    gutter: Dp,
    colors: DagaraColorTokens,
    testTag: String? = null,
) {
    val cardPad = if (isTablet) 20.dp else 16.dp
    Box(
        modifier = Modifier
            .padding(horizontal = gutter)
            .let { if (testTag != null) it.testTag(testTag) else it },
    ) {
        ListCard(colors = colors) {
            Column(modifier = Modifier.padding(horizontal = cardPad)) {
                rows.forEachIndexed { index, row ->
                    if (index > 0) {
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = if (row.isTotal) colors.garisHeader else colors.garis,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = row.label,
                            style = keuanganTextStyle(
                                14.sp,
                                20.sp,
                                fontWeight = if (row.isTotal) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (row.isTotal) colors.teks else colors.teksKedua,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (!row.prefixMuted.isNullOrBlank()) {
                                Text(
                                    text = row.prefixMuted,
                                    style = keuanganTextStyle(
                                        13.sp,
                                        18.sp,
                                        FontWeight.Medium,
                                        colors.teksKedua,
                                        tabularNumbers = true,
                                    ),
                                    modifier = Modifier.padding(end = 10.dp),
                                )
                            }
                            val resolvedColor = row.valueColor ?: when {
                                row.isZero -> colors.teksKedua
                                else -> colors.teks
                            }
                            Text(
                                text = row.value,
                                style = keuanganTextStyle(
                                    14.sp,
                                    20.sp,
                                    fontWeight = if (row.isTotal) FontWeight.Bold else FontWeight.Medium,
                                    color = resolvedColor,
                                    tabularNumbers = true,
                                ),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun LaporanFootnote(
    text: String,
    gutter: Dp,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
        modifier = modifier.padding(start = gutter + 4.dp, end = gutter + 4.dp, top = 8.dp),
    )
}

@Composable
internal fun LaporanTwoColumnRow(
    title: String,
    subtitle: String,
    amount: String,
    statusText: String = "",
    statusTone: LaporanBadgeTone = LaporanBadgeTone.NEUTRAL,
    showStatusDot: Boolean = false,
    showChevron: Boolean = false,
    subtitleMaxLines: Int = 1,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    onClick: (() -> Unit)? = null,
    testTag: String? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val hPadStart = if (isTablet) 20.dp else 16.dp
    val hPadEnd = if (showChevron) {
        if (isTablet) 16.dp else 12.dp
    } else {
        if (isTablet) 20.dp else 16.dp
    }
    val statusColor = when (statusTone) {
        LaporanBadgeTone.GOOD -> colors.hijau
        LaporanBadgeTone.AMBER -> colors.kuning
        LaporanBadgeTone.RED -> colors.merah
        LaporanBadgeTone.NEUTRAL -> colors.teksKedua
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .background(if (pressed && onClick != null) colors.disentuh else Color.Transparent)
            .let {
                if (onClick != null) {
                    it.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Button,
                        onClick = onClick,
                    )
                } else it
            }
            .let { if (testTag != null) it.testTag(testTag) else it }
            .padding(start = hPadStart, end = hPadEnd, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua, tabularNumbers = true),
                maxLines = subtitleMaxLines,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = amount,
                style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks, tabularNumbers = true),
                maxLines = 1,
            )
            if (statusText.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    if (showStatusDot && statusTone != LaporanBadgeTone.NEUTRAL) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(statusColor),
                        )
                    }
                    Text(
                        text = statusText,
                        style = keuanganTextStyle(
                            13.sp,
                            18.sp,
                            fontWeight = if (statusTone == LaporanBadgeTone.NEUTRAL) FontWeight.Normal else FontWeight.SemiBold,
                            color = statusColor,
                            tabularNumbers = true,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
        if (showChevron) {
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = KeuanganIcons.ChevronRight,
                contentDescription = null,
                tint = colors.teksKedua,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
internal fun LaporanMoreButton(
    text: String,
    colors: DagaraColorTokens,
    showChevron: Boolean = false,
    onClick: () -> Unit,
    testTag: String,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    HorizontalDivider(thickness = 1.dp, color = colors.garis)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .background(if (pressed) colors.disentuh else Color.Transparent)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .testTag(testTag),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            style = keuanganTextStyle(14.sp, 20.sp, FontWeight.SemiBold, colors.teks),
            maxLines = 1,
        )
        if (showChevron) {
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = KeuanganIcons.ChevronRight,
                contentDescription = null,
                tint = colors.teksKedua,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
internal fun LaporanEmptyState(
    icon: ImageVector,
    title: String,
    body: String,
    period: LaporanPeriodOption,
    colors: DagaraColorTokens,
    onShowThisMonth: (() -> Unit)? = null,
    testTag: String,
) {
    val showButton = period != LaporanPeriodOption.BULAN_INI && onShowThisMonth != null
    EmptyStateBlock(
        icon = icon,
        title = title,
        message = body,
        actionLabel = if (showButton) "Lihat bulan ini" else null,
        onAction = onShowThisMonth,
        colors = colors,
        actionTestTag = testTag,
    )
}

internal fun comparisonAnnotatedString(
    comparison: LaporanComparison,
    colors: DagaraColorTokens,
): AnnotatedString = buildAnnotatedString {
    if (comparison.arrowAndPercent.isNotEmpty()) {
        val color = when (comparison.tone) {
            LaporanBadgeTone.GOOD -> colors.hijau
            LaporanBadgeTone.RED -> colors.merah
            LaporanBadgeTone.AMBER -> colors.kuning
            LaporanBadgeTone.NEUTRAL -> colors.teksKedua
        }
        withStyle(SpanStyle(color = color, fontWeight = FontWeight.SemiBold)) {
            append(comparison.arrowAndPercent)
        }
    }
    if (comparison.suffixText.isNotEmpty()) {
        withStyle(SpanStyle(color = colors.teksKedua, fontWeight = FontWeight.Normal)) {
            append(comparison.suffixText)
        }
    }
}
