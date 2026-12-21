package id.dagara.app.ui.keuangan.shared

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.theme.DagaraColorTokens
import java.time.LocalDate

@Immutable
data class AgingCardBuckets(
    val current: Long = 0L,
    val days1To30: Long = 0L,
    val days31To60: Long = 0L,
    val over60: Long = 0L,
) {
    val total: Long get() = current + days1To30 + days31To60 + over60
}

/**
 * Kartu Umur tagihan sesuai `SPESIFIKASI.md` & `warna.json`:
 * 4 kelompok (Belum tempo, 1–30 hari, 31–60 hari, Lebih 60 hari).
 */
@Composable
internal fun AgingCard(
    buckets: AgingCardBuckets,
    loading: Boolean,
    errorMessage: String?,
    onRetry: (() -> Unit)?,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
    testTag: String = "aging-card",
) {
    val pulseAlpha = if (reduceMotion || !loading) 1f else {
        val transition = rememberInfiniteTransition(label = "aging_skeleton")
        val p by transition.animateFloat(
            initialValue = 1f,
            targetValue = 0.45f,
            animationSpec = infiniteRepeatable(tween(1200), RepeatMode.Reverse),
            label = "aging_skeleton_alpha",
        )
        p
    }
    val segments = listOf(
        Triple("Belum tempo", buckets.current, colors.umurBelum),
        Triple("1–30 hari", buckets.days1To30, colors.umur30),
        Triple("31–60 hari", buckets.days31To60, colors.umur60),
        Triple("Lebih 60 hari", buckets.over60, colors.umurLebih),
    )

    Surface(
        color = colors.permukaan,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, colors.garis),
        modifier = modifier.fillMaxWidth().testTag(testTag),
    ) {
        Column(
            modifier = Modifier.padding(
                start = if (isTablet) 24.dp else 16.dp,
                end = if (isTablet) 24.dp else 16.dp,
                top = if (isTablet) 18.dp else 14.dp,
                bottom = if (isTablet) 20.dp else 16.dp,
            ),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Umur tagihan",
                    style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = "dihitung dari jatuh tempo",
                    style = keuanganTextStyle(13.sp, 18.sp, FontWeight.Normal, colors.teksKedua),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (loading) {
                Spacer(modifier = Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .alpha(pulseAlpha)
                        .clip(RoundedCornerShape(5.dp))
                        .background(colors.kerangkaMemuat),
                )
                Spacer(modifier = Modifier.height(14.dp))
                if (isTablet) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        repeat(4) {
                            AgingSkeletonLegendItem(pulseAlpha, colors, Modifier.weight(1f))
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        repeat(2) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                AgingSkeletonLegendItem(pulseAlpha, colors, Modifier.weight(1f))
                                AgingSkeletonLegendItem(pulseAlpha, colors, Modifier.weight(1f))
                            }
                        }
                    }
                }
            } else if (!errorMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = errorMessage,
                        style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                        modifier = Modifier.weight(1f),
                    )
                    if (onRetry != null) {
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Coba lagi",
                            style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.tautan),
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(role = Role.Button, onClick = onRetry)
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                                .testTag("$testTag-retry"),
                        )
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(12.dp))
                val total = buckets.total
                val activeSegments = segments.filter { it.second > 0L }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(colors.garis),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (total > 0L) {
                        activeSegments.forEach { (_, value, color) ->
                            Box(
                                modifier = Modifier
                                    .weight(value.toFloat() / total.toFloat())
                                    .fillMaxHeight()
                                    .background(color),
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                if (isTablet) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        segments.forEach { (label, value, color) ->
                            AgingLegendItem(label, value, color, colors, Modifier.weight(1f))
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            AgingLegendItem(segments[0].first, segments[0].second, segments[0].third, colors, Modifier.weight(1f))
                            AgingLegendItem(segments[1].first, segments[1].second, segments[1].third, colors, Modifier.weight(1f))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            AgingLegendItem(segments[2].first, segments[2].second, segments[2].third, colors, Modifier.weight(1f))
                            AgingLegendItem(segments[3].first, segments[3].second, segments[3].third, colors, Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AgingLegendItem(
    label: String,
    amount: Long,
    dotColor: Color,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
) {
    val isZero = amount <= 0L
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Text(
                text = label,
                style = keuanganTextStyle(13.sp, 18.sp, FontWeight.Normal, colors.teksKedua),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = formatRupiahFull(amount.coerceAtLeast(0L)),
            style = keuanganTextStyle(
                14.sp,
                20.sp,
                if (isZero) FontWeight.Medium else FontWeight.SemiBold,
                if (isZero) colors.teksKedua else colors.teks,
                tabularNumbers = true,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 16.dp),
        )
    }
}

@Composable
private fun AgingSkeletonLegendItem(
    alpha: Float,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.6f)
                .height(12.dp)
                .alpha(alpha)
                .clip(RoundedCornerShape(6.dp))
                .background(colors.kerangkaMemuat),
        )
        Box(
            modifier = Modifier
                .padding(start = 16.dp)
                .fillMaxWidth(0.7f)
                .height(14.dp)
                .alpha(alpha)
                .clip(RoundedCornerShape(7.dp))
                .background(colors.kerangkaMemuat),
        )
    }
}

/** Kotak tanggal 44x44 sudut 12dp sesuai SPESIFIKASI (hari ini berwarna hijau). */
@Composable
internal fun KeuanganDateTile(
    date: LocalDate?,
    today: LocalDate,
    isMuted: Boolean = false,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
) {
    val isToday = date != null && date == today
    val dayText = date?.dayOfMonth?.toString() ?: "–"
    val monthText = date?.let { monthShortId[it.monthValue - 1] } ?: ""
    val tileBg = if (colors.isDark) colors.kerangkaMemuat else colors.permukaan
    val numberColor = if (isToday) colors.hijau else colors.teks
    val monthColor = if (isToday) colors.hijau else colors.teksKedua

    Surface(
        color = tileBg,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, colors.garis),
        shadowElevation = 1.dp,
        modifier = modifier
            .size(44.dp)
            .alpha(if (isMuted) 0.7f else 1f),
    ) {
        Column(
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = dayText,
                style = keuanganTextStyle(16.sp, 18.sp, FontWeight.Bold, numberColor, tabularNumbers = true),
                maxLines = 1,
            )
            if (monthText.isNotEmpty()) {
                Text(
                    text = monthText,
                    style = keuanganTextStyle(11.sp, 14.sp, FontWeight.SemiBold, monthColor),
                    maxLines = 1,
                )
            }
        }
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
    rightSubAnnotated: AnnotatedString? = null,
    isLoading: Boolean = false,
    reduceMotion: Boolean = false,
    leftSubIsLoading: Boolean = isLoading,
) {
    val alpha = if (!isLoading || reduceMotion) 1f else {
        val transition = rememberInfiniteTransition(label = "keuangan_summary_skeleton")
        val p by transition.animateFloat(
            initialValue = 1f,
            targetValue = 0.45f,
            animationSpec = infiniteRepeatable(tween(1200), RepeatMode.Reverse),
            label = "keuangan_summary_skeleton_alpha",
        )
        p
    }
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
            if (leftSubIsLoading) {
                Box(
                    modifier = Modifier
                        .padding(vertical = 2.dp)
                        .width(88.dp)
                        .height(14.dp)
                        .alpha(alpha)
                        .clip(RoundedCornerShape(7.dp))
                        .background(colors.kerangkaMemuat),
                )
            } else {
                Text(leftSub, style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua))
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (isLoading) {
                Box(
                    modifier = Modifier
                        .padding(vertical = 3.dp)
                        .width(104.dp)
                        .height(22.dp)
                        .alpha(alpha)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.kerangkaMemuat),
                )
                Text("Memuat…", style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua), maxLines = 1)
            } else {
                Text(
                    rightAmount,
                    style = keuanganTextStyle(22.sp, 28.sp, FontWeight.Bold, colors.teks, tabularNumbers = true),
                    maxLines = 1,
                )
                if (rightSubAnnotated != null) {
                    Text(
                        text = rightSubAnnotated,
                        style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                        maxLines = 1,
                    )
                } else {
                    Text(rightSub, style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua), maxLines = 1)
                }
            }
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
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        color = colors.permukaan,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, colors.garis),
        modifier = modifier.fillMaxWidth(),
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
        val transition = rememberInfiniteTransition(label = "keuangan_list_skeleton")
        val p by transition.animateFloat(
            initialValue = 1f,
            targetValue = 0.45f,
            animationSpec = infiniteRepeatable(tween(1200), RepeatMode.Reverse),
            label = "keuangan_list_skeleton_alpha",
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
    actionTestTag: String = "kas-harian-empty-action",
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
                    .testTag(actionTestTag),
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
