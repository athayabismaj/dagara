package id.dagara.app.ui.dashboard.owner

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import id.dagara.app.ui.components.offline.OfflineDataTimestampLabel
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.theme.ChipBg
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OwnerBorder
import id.dagara.app.ui.theme.OwnerDivider
import id.dagara.app.ui.theme.OwnerTextMuted
import id.dagara.app.ui.theme.SurfaceWhite
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

private val HISTORY_WIB_ZONE = ZoneId.of("Asia/Jakarta")

internal val OwnerHistoryLunasDotColor = Color(0xFF1F9D63)
internal val OwnerHistoryAmberDotColor = Color(0xFFD49A00)
internal val OwnerHistoryVoidedDotColor = Color(0xFF94A3B8)

/**
 * Tata letak adaptif daftar riwayat transaksi Owner (Penjualan / Pembelian) untuk ponsel dan tablet,
 * lengkap dengan infinite scroll, cap putih bertumpuk 28dp di ponsel, panel kiri hijau + panel daftar
 * di tablet, serta footer pagination otomatis.
 */
@Composable
internal fun <T> OwnerHistoryDataLayout(
    items: List<T>,
    itemKey: (T) -> Any,
    title: String,
    panelTitle: String,
    sortLabel: String,
    sortLabelTestTag: String,
    searchPlaceholder: String,
    backTestTag: String,
    searchTestTag: String,
    filterTestTag: String,
    searchBackTestTag: String,
    searchInputTestTag: String,
    searchClearTestTag: String,
    searchContentDescription: String,
    filterContentDescription: String,
    listTestTag: String,
    headerCapKey: String,
    topControlsKey: String,
    footerKey: String,
    loadingText: String,
    endText: String,
    footerTestTag: String,
    retryTestTag: String,
    footerStatus: PelangganFooterStatus,
    hasMorePages: Boolean,
    isSearchExpanded: Boolean,
    searchQuery: String,
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchChanged: (String) -> Unit,
    onOpenFilter: () -> Unit,
    onLoadMore: () -> Unit,
    onRetryLoadMore: () -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    heroSummary: @Composable (isTablet: Boolean) -> Unit,
    itemContent: @Composable (T) -> Unit,
    modifier: Modifier = Modifier,
    autoFocusSearch: Boolean = true,
    listState: LazyListState = rememberLazyListState(),
    offlineDataLabel: String? = null,
    topNoticeContent: (@Composable () -> Unit)? = null,
    activeNavDestination: DashboardNavDestination = DashboardNavDestination.TRANSAKSI,
    isFiltered: Boolean = false,
    topActionContent: (@Composable () -> Unit)? = null,
    statsContent: (@Composable (isTablet: Boolean) -> Unit)? = null,
    showCollapsedAddCta: Boolean = false,
    collapsedAddTestTag: String = "",
    collapsedAddContentDescription: String = "",
    onAddClick: () -> Unit = {},
    initialPhoneHeaderCollapsed: Boolean = false,
    dividerStartPadding: Dp = 52.dp,
    phoneFloatingActions: List<OwnerSpeedDialAction> = emptyList(),
    phoneFloatingSpeedDialTestTag: String = "history-speed-dial-fab",
    phoneFloatingSpeedDialContentDescription: String = "Menu aksi",
    showBackButton: Boolean = true,
    trailingTopBarAction: OwnerTopBarIconAction? = null,
) {
    OwnerSecondaryLazyListScaffold(
        title = title,
        items = items,
        itemKey = itemKey,
        footerStatus = footerStatus,
        hasMorePages = hasMorePages,
        listTestTag = listTestTag,
        topBar = { isCollapsed ->
            OwnerSecondaryTopBar(
                title = title,
                isSearchExpanded = isSearchExpanded,
                searchQuery = searchQuery,
                isFiltered = isFiltered,
                showCollapsedAddCta = isCollapsed && showCollapsedAddCta && !isSearchExpanded,
                showBackButton = showBackButton,
                onBack = onBack,
                onOpenSearch = onOpenSearch,
                onCloseSearch = onCloseSearch,
                onSearchChanged = onSearchChanged,
                autoFocusSearch = autoFocusSearch,
                backTestTag = backTestTag,
                searchTestTag = searchTestTag,
                filterTestTag = filterTestTag,
                searchBackTestTag = searchBackTestTag,
                searchInputTestTag = searchInputTestTag,
                searchClearTestTag = searchClearTestTag,
                searchPlaceholder = searchPlaceholder,
                searchContentDescription = searchContentDescription,
                filterContentDescription = filterContentDescription,
                onOpenFilter = onOpenFilter,
                collapsedAddTestTag = collapsedAddTestTag,
                collapsedAddContentDescription = collapsedAddContentDescription,
                onAddClick = onAddClick,
                trailingAction = trailingTopBarAction,
            )
        },
        summaryContent = heroSummary,
        statsContent = statsContent,
        phoneCollapsibleSheetHeader = if (phoneFloatingActions.isNotEmpty()) null else topActionContent,
        tabletTopSheetHeader = topActionContent,
        topNoticeContent = topNoticeContent,
        sectionHeaderContent = { isTablet ->
            Column(modifier = Modifier.fillMaxWidth()) {
                OwnerSecondarySectionHeaderRow(
                    sectionTitle = panelTitle,
                    sortLabel = sortLabel,
                    sortTestTag = sortLabelTestTag,
                    isTablet = isTablet
                )
                if (!offlineDataLabel.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    OfflineDataTimestampLabel(
                        label = offlineDataLabel,
                        color = OwnerTextMuted,
                        modifier = Modifier.testTag("sales-history-offline-label"),
                    )
                }
            }
        },
        itemContent = { item, _ ->
            itemContent(item)
        },
        footerContent = {
            ListFooterState(
                status = footerStatus,
                onRetry = onRetryLoadMore,
                loadingText = loadingText,
                endText = endText,
                footerTestTag = footerTestTag,
                retryTestTag = retryTestTag
            )
        },
        onLoadMore = onLoadMore,
        onNavSelect = onNavSelect,
        activeNavDestination = activeNavDestination,
        listState = listState,
        initialPhoneHeaderCollapsed = initialPhoneHeaderCollapsed,
        dividerStartPadding = dividerStartPadding,
        phoneFloatingActions = phoneFloatingActions,
        showPhoneFloatingActions = !isSearchExpanded,
        phoneFloatingSpeedDialTestTag = phoneFloatingSpeedDialTestTag,
        phoneFloatingSpeedDialContentDescription = phoneFloatingSpeedDialContentDescription,
        modifier = modifier
    )
}

/**
 * Baris daftar transaksi riwayat Owner (Penjualan / Pembelian): avatar lingkaran 40dp + titik status 12dp,
 * judul & subjudul `kode · status` satu baris adaptif, nominal & waktu rata kanan, serta chevron 20dp.
 */
@Composable
internal fun OwnerHistoryTransactionRow(
    title: String,
    codeLabel: String,
    statusLabel: String,
    statusTextColor: Color,
    statusDotColor: Color,
    icon: ImageVector,
    iconTint: Color,
    iconSize: Dp,
    totalLabel: String,
    dateLabel: String,
    rowTestTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    titleColor: Color = Ink
) {
    val subtitleAnnotated = remember(codeLabel, statusLabel, statusTextColor) {
        buildAnnotatedString {
            append(codeLabel)
            append(" \u00B7 ")
            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = statusTextColor)) {
                append(statusLabel)
            }
        }
    }

    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    var leftColWidthPx by remember { mutableIntStateOf(0) }
    val subtitleSize = remember(subtitleAnnotated, leftColWidthPx, density.fontScale) {
        if (leftColWidthPx <= 0) {
            13.sp
        } else {
            val candidates = listOf(13f, 12f, 11f, 10f)
            candidates.firstOrNull { sizeSp ->
                textMeasurer.measure(
                    text = subtitleAnnotated,
                    style = ownerTextStyle(
                        fontSize = sizeSp.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Normal,
                        color = Muted,
                        tabularNumbers = true
                    ),
                    maxLines = 1,
                    softWrap = false
                ).size.width <= leftColWidthPx
            }?.sp ?: 10.sp
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(vertical = 16.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = "$title, $codeLabel, $statusLabel, $totalLabel, $dateLabel"
            }
            .testTag(rowTestTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OwnerHistoryStatusAvatar(
            icon = icon,
            iconTint = iconTint,
            iconSize = iconSize,
            dotColor = statusDotColor,
            statusDescription = statusLabel
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .onSizeChanged { leftColWidthPx = it.width }
        ) {
            Text(
                text = title,
                style = ownerTextStyle(
                    fontSize = 16.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium,
                    color = titleColor
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.cssLineBoxHeight(20.dp)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitleAnnotated,
                style = ownerTextStyle(
                    fontSize = subtitleSize,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Normal,
                    color = Muted,
                    tabularNumbers = true
                ),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Visible,
                modifier = Modifier.cssLineBoxHeight(18.dp)
            )
        }

        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = totalLabel,
                style = ownerTextStyle(
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Ink,
                    tabularNumbers = true
                ),
                maxLines = 1,
                modifier = Modifier.cssLineBoxHeight(20.dp)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = dateLabel,
                style = ownerTextStyle(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Normal,
                    color = Muted,
                    tabularNumbers = true
                ),
                maxLines = 1,
                modifier = Modifier.cssLineBoxHeight(18.dp)
            )
        }

        Box(
            modifier = Modifier.size(20.dp),
            contentAlignment = Alignment.Center
        ) {
            OwnerVectorIcon(
                imageVector = OwnerIcons.ChevronRight,
                tint = Muted,
                size = 20.dp
            )
        }
    }
}

@Composable
internal fun OwnerHistoryStatusAvatar(
    icon: ImageVector,
    iconTint: Color,
    iconSize: Dp,
    dotColor: Color,
    statusDescription: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(40.dp)
            .semantics { contentDescription = statusDescription }
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(SurfaceWhite)
                .border(1.dp, OwnerBorder, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            OwnerVectorIcon(
                imageVector = icon,
                tint = iconTint,
                size = iconSize
            )
        }

        OwnerHistoryStatusDot(
            color = dotColor,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset(x = 1.dp, y = 1.dp)
        )
    }
}

@Composable
internal fun OwnerHistoryStatusDot(
    color: Color,
    modifier: Modifier = Modifier,
    borderColor: Color = SurfaceWhite
) {
    Box(
        modifier = modifier
            .size(12.dp)
            .clip(CircleShape)
            .background(color)
            .border(2.dp, borderColor, CircleShape)
    )
}

@Composable
internal fun OwnerHistoryLoadingSkeleton(
    compact: Boolean,
    modifier: Modifier = Modifier
) {
    val count = if (compact) 4 else 6
    Column(modifier = modifier.fillMaxWidth()) {
        repeat(count) { index ->
            if (index > 0) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 52.dp)
                        .height(1.dp)
                        .background(OwnerDivider)
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 72.dp)
                    .padding(vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(ChipBg)
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.55f)
                            .height(16.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(ChipBg)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.4f)
                            .height(13.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(ChipBg)
                    )
                }
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(84.dp)
                            .height(15.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(ChipBg)
                    )
                    Box(
                        modifier = Modifier
                            .width(44.dp)
                            .height(12.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(ChipBg)
                    )
                }
            }
        }
    }
}

internal fun formatHistoryShortDateTime(
    raw: String,
    currentYear: Int = LocalDate.now(HISTORY_WIB_ZONE).year
): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return ""
    val zoned: ZonedDateTime? = runCatching {
        OffsetDateTime.parse(trimmed).atZoneSameInstant(HISTORY_WIB_ZONE)
    }.getOrNull()
        ?: runCatching { Instant.parse(trimmed).atZone(HISTORY_WIB_ZONE) }.getOrNull()
        ?: runCatching { LocalDateTime.parse(trimmed).atZone(HISTORY_WIB_ZONE) }.getOrNull()

    if (zoned != null) {
        val localDate = zoned.toLocalDate()
        val dateText = if (localDate.year == currentYear) {
            "${localDate.dayOfMonth} ${indonesianShortMonth(localDate.monthValue)}"
        } else {
            formatIndonesianDateShort(localDate)
        }
        val timeText = String.format(Locale.ROOT, "%02d:%02d", zoned.hour, zoned.minute)
        return "$dateText, $timeText"
    }

    runCatching {
        val date = LocalDate.parse(trimmed.take(10))
        return if (date.year == currentYear) {
            "${date.dayOfMonth} ${indonesianShortMonth(date.monthValue)}"
        } else {
            formatIndonesianDateShort(date)
        }
    }
    return trimmed.take(16)
}
