package id.dagara.app.ui.transaksi.riwayat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.HistoryListSummary
import id.dagara.app.ui.dashboard.owner.OwnerBerandaDimens
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.keuangan.shared.HeaderIconButton
import id.dagara.app.ui.keuangan.shared.KeuanganSearchRow
import id.dagara.app.ui.keuangan.shared.SkeletonCard
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.transaksi.formatCountId
import id.dagara.app.ui.transaksi.formatHistoryCountSubtitle

@Composable
internal fun RiwayatTopHeader(
    title: String,
    searchPlaceholder: String,
    isTablet: Boolean,
    isScrolled: Boolean,
    showBackButton: Boolean,
    isSearchExpanded: Boolean,
    searchQuery: String,
    hasActiveFilterDot: Boolean,
    colors: DagaraColorTokens,
    testTagPrefix: String,
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onCloseSearch: () -> Unit,
    onOpenFilter: () -> Unit,
    extraTrailingIcon: ImageVector? = null,
    extraTrailingDescription: String? = null,
    onExtraTrailingClick: (() -> Unit)? = null,
    extraTrailingTestTag: String? = null,
    autoFocusSearch: Boolean = true,
) {
    val gutter = if (isTablet) 32.dp else 8.dp
    Surface(
        color = colors.headerSidebarBilahBawah,
        shadowElevation = if (isScrolled) 4.dp else 0.dp,
        modifier = Modifier.fillMaxWidth().testTag("$testTagPrefix-header"),
    ) {
        Column(modifier = Modifier.statusBarsPadding()) {
            if (isSearchExpanded) {
                KeuanganSearchRow(
                    isTablet = isTablet,
                    gutter = if (isTablet) 32.dp else 16.dp,
                    query = searchQuery,
                    placeholder = searchPlaceholder,
                    testTagPrefix = testTagPrefix,
                    colors = colors,
                    onQueryChange = onSearchQueryChange,
                    onClose = onCloseSearch,
                    autoFocus = autoFocusSearch,
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (isTablet) OwnerBerandaDimens.headerTinggiMinTablet else OwnerBerandaDimens.headerTinggiHP)
                        .padding(start = if (isTablet) 22.dp else 6.dp, end = gutter),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (isTablet) 8.dp else 4.dp),
                ) {
                    if (showBackButton) {
                        HeaderIconButton(
                            icon = KeuanganIcons.ChevronLeft,
                            description = "Kembali",
                            tint = colors.teks,
                            colors = colors,
                            onClick = onBack,
                            testTag = "$testTagPrefix-back-btn",
                        )
                    }
                    Text(
                        text = title,
                        style = keuanganTextStyle(
                            fontSize = if (isTablet) 20.sp else 17.sp,
                            lineHeight = if (isTablet) 28.sp else 24.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.teks,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = if (!showBackButton && !isTablet) 10.dp else 2.dp),
                    )
                    if (extraTrailingIcon != null && onExtraTrailingClick != null && extraTrailingDescription != null) {
                        HeaderIconButton(
                            icon = extraTrailingIcon,
                            description = extraTrailingDescription,
                            tint = colors.teks,
                            colors = colors,
                            onClick = onExtraTrailingClick,
                            testTag = extraTrailingTestTag ?: "$testTagPrefix-extra-action",
                        )
                    }
                    HeaderIconButton(
                        icon = KeuanganIcons.Search,
                        description = searchPlaceholder,
                        tint = colors.teks,
                        colors = colors,
                        onClick = onOpenSearch,
                        testTag = "$testTagPrefix-search-btn",
                    )
                    HeaderIconButton(
                        icon = KeuanganIcons.Sliders,
                        description = if (hasActiveFilterDot) "Filter, ada filter aktif" else "Filter",
                        tint = colors.teks,
                        colors = colors,
                        showDot = hasActiveFilterDot,
                        dotTestTag = "$testTagPrefix-filter-dot",
                        onClick = onOpenFilter,
                        testTag = "$testTagPrefix-filter-btn",
                    )
                }
            }
            HorizontalDivider(thickness = 1.dp, color = colors.garisHeader)
        }
    }
}

/**
 * Ringkasan riwayat tanpa kartu (`SPESIFIKASI.md` poin 7 & 9).
 * Nominal hanya ditampilkan dari `meta.summary` server saat online; bila null atau offline, disembunyikan.
 */
@Composable
internal fun RiwayatSummarySection(
    title: String,
    periodLabel: String,
    unitLabel: String,
    summary: HistoryListSummary?,
    totalCountFallback: Long?,
    isOffline: Boolean,
    isLoading: Boolean,
    gutter: Dp,
    colors: DagaraColorTokens,
    testTagPrefix: String,
    onPeriodClick: () -> Unit,
) {
    val showServerAmounts = !isOffline && summary != null
    val countText = when {
        showServerAmounts -> formatHistoryCountSubtitle(
            count = summary!!.transactionCount,
            unit = unitLabel,
            voidedCount = summary.voidedCount,
        )
        totalCountFallback != null -> formatHistoryCountSubtitle(totalCountFallback, unitLabel)
        else -> ""
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = gutter + 4.dp)
            .testTag("$testTagPrefix-summary"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks),
                )
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button, onClick = onPeriodClick)
                        .semantics { contentDescription = "Ubah periode, sekarang $periodLabel" }
                        .padding(vertical = 2.dp, horizontal = 2.dp)
                        .testTag("$testTagPrefix-period-btn"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = periodLabel,
                        style = keuanganTextStyle(13.sp, 18.sp, FontWeight.Medium, colors.teksKedua),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Icon(
                        imageVector = KeuanganIcons.ChevronDown,
                        contentDescription = null,
                        tint = colors.teksKedua,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                when {
                    isLoading -> {
                        Text(
                            text = "Memuat…",
                            style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                        )
                    }
                    showServerAmounts -> {
                        Text(
                            text = formatRupiahFull(summary!!.totalAmount),
                            style = keuanganTextStyle(22.sp, 28.sp, FontWeight.Bold, colors.teks, tabularNumbers = true),
                            maxLines = 1,
                        )
                        Text(
                            text = countText,
                            style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                            maxLines = 1,
                        )
                    }
                    countText.isNotEmpty() -> {
                        Text(
                            text = countText,
                            style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks, tabularNumbers = true),
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        if (!isLoading && showServerAmounts && summary!!.unpaidAmount > 0L) {
            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(thickness = 1.dp, color = colors.garis)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
                    .testTag("$testTagPrefix-unpaid-row"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "Belum lunas",
                        style = keuanganTextStyle(14.sp, 20.sp, FontWeight.Medium, colors.teks),
                    )
                    Text(
                        text = "${formatCountId(summary.unpaidCount)} $unitLabel",
                        style = keuanganTextStyle(12.sp, 16.sp, color = colors.teksKedua),
                    )
                }
                Text(
                    text = formatRupiahFull(summary.unpaidAmount),
                    style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks, tabularNumbers = true),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
internal fun RiwayatLoadMoreFooter(
    isLoadingMore: Boolean,
    loadMoreError: String?,
    hasMore: Boolean,
    loadedCount: Int,
    unitLabel: String,
    gutter: Dp,
    reduceMotion: Boolean,
    colors: DagaraColorTokens,
    onRetry: () -> Unit,
) {
    when {
        isLoadingMore -> {
            Box(modifier = Modifier.padding(top = 12.dp)) {
                SkeletonCard(count = 2, gutter = gutter, colors = colors, reduceMotion = reduceMotion)
            }
        }
        loadMoreError != null -> {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = gutter, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Gagal memuat",
                    style = keuanganTextStyle(14.sp, 20.sp, FontWeight.SemiBold, colors.teks),
                    textAlign = TextAlign.Center,
                )
                Box(
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, colors.garisHeader, RoundedCornerShape(10.dp))
                        .clickable(role = Role.Button, onClick = onRetry)
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Coba lagi",
                        style = keuanganTextStyle(14.sp, 20.sp, FontWeight.SemiBold, colors.tautan),
                    )
                }
            }
        }
        !hasMore && loadedCount > 20 -> {
            Text(
                text = "Semua $unitLabel sudah ditampilkan",
                style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp, horizontal = gutter),
            )
        }
    }
}
