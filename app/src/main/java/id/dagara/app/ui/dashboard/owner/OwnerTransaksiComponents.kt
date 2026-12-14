package id.dagara.app.ui.dashboard.owner

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.OwnerAmberInk
import id.dagara.app.ui.theme.OwnerGreenInk
import id.dagara.app.ui.theme.OwnerHeroGreen
import id.dagara.app.ui.theme.OwnerIconTintSoft
import id.dagara.app.ui.theme.OwnerLine
import id.dagara.app.ui.theme.OwnerQuickActionSurface
import id.dagara.app.ui.theme.OwnerSyncDot
import id.dagara.app.ui.theme.OwnerTextMuted
import id.dagara.app.ui.theme.OwnerTextPrimary

private val EmptyPhoneIconColor = Color(0xFF3A3D3B)

internal fun TransaksiTab.displayLabel(): String = when (this) {
    TransaksiTab.PENJUALAN -> "Penjualan"
    TransaksiTab.PEMBELIAN -> "Pembelian"
}

/**
 * Chip periode untuk layar Keuangan yang belum bermigrasi ke GreenHeaderStatusPill.
 */
@Composable
internal fun TransaksiPeriodStatusChip(
    label: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(Color.Black.copy(alpha = 0.20f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(OwnerSyncDot)
        )
        Text(
            text = label,
            style = ownerTextStyle(
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Medium,
                color = OnBrand
            ),
            maxLines = 1
        )
    }
}

/**
 * Kontrol segmen Penjualan / Pembelian di dalam header hijau (HP dan tablet).
 */
@Composable
internal fun TransaksiSegmentedControl(
    selectedTab: TransaksiTab,
    onTabChange: (TransaksiTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val options = remember {
        listOf(
            GreenSegmentedOption(
                value = TransaksiTab.PENJUALAN,
                label = "Penjualan",
                icon = OwnerIcons.Receipt,
                testTag = "transaksi-segment-PENJUALAN"
            ),
            GreenSegmentedOption(
                value = TransaksiTab.PEMBELIAN,
                label = "Pembelian",
                icon = OwnerIcons.Truck,
                testTag = "transaksi-segment-PEMBELIAN"
            )
        )
    }

    GreenHeaderSegmentedControl(
        options = options,
        selectedValue = selectedTab,
        onSelect = { tab ->
            if (tab != selectedTab) {
                onTabChange(tab)
            }
        },
        groupContentDescription = "Jenis transaksi",
        modifier = modifier,
        testTag = "transaksi-segmented-control"
    )
}

/**
 * Tombol aksi utama (CTA): tinggi 56dp, radius 18dp, latar hijau #23664C,
 * ikon 22dp, teks 16sp SemiBold putih, jarak 10dp.
 */
@Composable
internal fun TransaksiPrimaryCtaButton(
    tab: TransaksiTab,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val label = if (tab == TransaksiTab.PENJUALAN) "Catat jual" else "Tambah barang masuk"
    val icon = if (tab == TransaksiTab.PENJUALAN) OwnerIcons.Cart else OwnerIcons.Plus

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(OwnerHeroGreen)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .semantics { contentDescription = label }
            .testTag("transaksi-primary-cta"),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OwnerVectorIcon(
            imageVector = icon,
            tint = OnBrand,
            size = 22.dp
        )
        Text(
            text = label,
            style = ownerTextStyle(
                fontSize = 16.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = OnBrand
            ),
            maxLines = 1
        )
    }
}

/**
 * Tombol aksi utama versi kompak untuk bar header hijau saat di-scroll di HP (di samping avatar profil).
 */
@Composable
internal fun TransaksiCollapsedHeaderCta(
    tab: TransaksiTab,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val label = if (tab == TransaksiTab.PENJUALAN) "Catat jual" else "Barang masuk"
    val fullDescription = if (tab == TransaksiTab.PENJUALAN) "Catat jual" else "Tambah barang masuk"
    val icon = if (tab == TransaksiTab.PENJUALAN) OwnerIcons.Cart else OwnerIcons.Plus

    GreenHeaderCollapsedActionPill(
        label = label,
        icon = icon,
        contentDescription = fullDescription,
        testTag = "transaksi-collapsed-cta",
        onClick = onClick,
        modifier = modifier
    )
}

/**
 * Header seksi daftar aktivitas: judul di kiri, tautan "Lihat riwayat" (48dp sentuh) di kanan,
 * serta baris meta opsional di tablet Penjualan ("Hari ini · N struk").
 */
@Composable
internal fun TransaksiActivitySectionHeader(
    tab: TransaksiTab,
    isTablet: Boolean,
    onSeeHistory: () -> Unit,
    modifier: Modifier = Modifier,
    tabletMetaText: String? = null
) {
    val title = if (tab == TransaksiTab.PENJUALAN) "Aktivitas penjualan" else "Aktivitas pembelian"
    val titleSize = if (isTablet) 16.sp else 17.sp
    val linkSize = if (isTablet) 14.sp else 15.sp

    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(if (!isTablet) Modifier.padding(horizontal = 21.dp) else Modifier)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = ownerTextStyle(
                    fontSize = titleSize,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = OwnerTextPrimary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            Spacer(modifier = Modifier.width(12.dp))

            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = onSeeHistory
                    )
                    .padding(start = 12.dp, top = 12.dp, bottom = 12.dp)
                    .semantics { contentDescription = "Lihat riwayat" }
                    .testTag("transaksi-see-history"),
                contentAlignment = Alignment.CenterEnd
            ) {
                Text(
                    text = "Lihat riwayat",
                    style = ownerTextStyle(
                        fontSize = linkSize,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = OwnerGreenInk
                    ),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        if (isTablet && !tabletMetaText.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = tabletMetaText,
                style = ownerTextStyle(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = OwnerTextMuted
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Daftar aktivitas transaksi:
 * - HP: ikon polos 24dp di kiri (padding 28dp), jarak 23dp ke teks, tinggi min 78dp, garis pemisah dari teks.
 * - Tablet: ikon dalam lingkaran tint-soft 40dp, tinggi min 76dp, garis pemisah dari teks.
 */
@Composable
internal fun TransaksiActivityList(
    tab: TransaksiTab,
    items: List<TransaksiItemUi>,
    loading: Boolean,
    isTablet: Boolean,
    onItemClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        when {
            loading -> {
                TransaksiLoadingSkeleton(isTablet = isTablet)
            }

            items.isEmpty() -> {
                TransaksiEmptyState(
                    tab = tab,
                    isTablet = isTablet,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = if (isTablet) 0.dp else 32.dp,
                            top = if (isTablet) 32.dp else 48.dp,
                            end = if (isTablet) 0.dp else 32.dp
                        )
                )
            }

            else -> {
                items.forEachIndexed { index, item ->
                    val icon = if (item.kind == TransaksiItemKind.SALE) {
                        OwnerIcons.Receipt
                    } else {
                        OwnerIcons.Truck
                    }
                    val formattedAmount = formatRupiahIdr(item.amount)
                    val subtitleColor = if (item.unpaid) OwnerAmberInk else OwnerTextMuted
                    val semanticsLabel = "${item.title}, ${item.subtitle}, $formattedAmount"

                    if (isTablet) {
                        if (index > 0) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 52.dp)
                                    .height(1.dp)
                                    .background(OwnerLine)
                            )
                        }
                        OwnerTransactionRow(
                            item = TransactionUi(
                                id = item.id,
                                title = item.title,
                                subtitle = item.subtitle,
                                amount = item.amount.toDouble()
                            ),
                            avatarBackground = OwnerIconTintSoft,
                            balanceHidden = false,
                            onClick = { onItemClick(item.id) },
                            icon = icon,
                            subtitleColor = subtitleColor,
                            formattedAmount = formattedAmount,
                            semanticsLabel = semanticsLabel,
                            subtitleFontSize = 13,
                            minRowHeight = 76.dp,
                            iconGap = 12.dp,
                            modifier = Modifier.testTag("transaksi-row-${item.id}")
                        )
                    } else {
                        PhoneTransaksiRow(
                            title = item.title,
                            subtitle = item.subtitle,
                            formattedAmount = formattedAmount,
                            icon = icon,
                            subtitleColor = subtitleColor,
                            showTopDivider = index > 0,
                            semanticsLabel = semanticsLabel,
                            onClick = { onItemClick(item.id) },
                            modifier = Modifier.testTag("transaksi-row-${item.id}")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PhoneTransaksiRow(
    title: String,
    subtitle: String,
    formattedAmount: String,
    icon: ImageVector,
    subtitleColor: Color,
    showTopDivider: Boolean,
    semanticsLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = semanticsLabel
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(start = 28.dp, end = 21.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OwnerVectorIcon(
            imageVector = icon,
            tint = OwnerGreenInk,
            size = 24.dp
        )

        Spacer(modifier = Modifier.width(23.dp))

        Row(
            modifier = Modifier
                .weight(1f)
                .then(
                    if (showTopDivider) {
                        Modifier.drawBehind {
                            val strokePx = 1.dp.toPx()
                            drawLine(
                                color = OwnerLine,
                                start = Offset(0f, strokePx / 2f),
                                end = Offset(size.width, strokePx / 2f),
                                strokeWidth = strokePx
                            )
                        }
                    } else {
                        Modifier
                    }
                )
                .heightIn(min = 78.dp)
                .padding(vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = title,
                    style = ownerTextStyle(
                        fontSize = 16.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Medium,
                        color = OwnerTextPrimary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = ownerTextStyle(
                        fontSize = 14.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Normal,
                        color = subtitleColor
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Text(
                text = formattedAmount,
                style = ownerTextStyle(
                    fontSize = 16.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = OwnerTextPrimary,
                    tabularNumbers = true
                ),
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
internal fun TransaksiEmptyState(
    tab: TransaksiTab,
    isTablet: Boolean,
    modifier: Modifier = Modifier
) {
    val emptyIcon = if (tab == TransaksiTab.PENJUALAN) OwnerIcons.Receipt else OwnerIcons.Truck
    val emptyTitle = if (tab == TransaksiTab.PENJUALAN) {
        "Belum ada penjualan"
    } else {
        "Belum ada pembelian"
    }
    val emptySubtitle = if (tab == TransaksiTab.PENJUALAN) {
        "Penjualan kasir yang selesai akan muncul otomatis di sini."
    } else {
        "Faktur barang masuk akan muncul di sini setelah dicatat."
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = if (isTablet) Modifier.size(72.dp) else Modifier,
            contentAlignment = Alignment.Center
        ) {
            OwnerVectorIcon(
                imageVector = emptyIcon,
                tint = if (isTablet) OwnerGreenInk else EmptyPhoneIconColor,
                size = 30.dp
            )
        }

        Spacer(modifier = Modifier.height(if (isTablet) 8.dp else 14.dp))

        Text(
            text = emptyTitle,
            style = ownerTextStyle(
                fontSize = if (isTablet) 17.sp else 16.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.SemiBold,
                color = OwnerTextPrimary
            ),
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = emptySubtitle,
            style = ownerTextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Normal,
                color = OwnerTextMuted
            ),
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 300.dp)
        )
    }
}

@Composable
private fun TransaksiLoadingSkeleton(isTablet: Boolean) {
    val skeletonCount = if (isTablet) 6 else 4
    repeat(skeletonCount) { index ->
        if (index > 0) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = if (isTablet) 52.dp else 75.dp,
                        end = if (isTablet) 0.dp else 21.dp
                    )
                    .height(1.dp)
                    .background(OwnerLine)
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = if (isTablet) 0.dp else 28.dp,
                    end = if (isTablet) 0.dp else 21.dp,
                    top = 12.dp,
                    bottom = 12.dp
                )
                .heightIn(min = if (isTablet) 52.dp else 54.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (isTablet) 12.dp else 23.dp)
        ) {
            if (isTablet) {
                Box(
                    modifier = Modifier.size(40.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(OwnerQuickActionSurface)
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(OwnerQuickActionSurface)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(128.dp)
                        .height(16.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(OwnerQuickActionSurface)
                )
                Box(
                    modifier = Modifier
                        .width(88.dp)
                        .height(14.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(OwnerQuickActionSurface)
                )
            }
            Box(
                modifier = Modifier
                    .width(78.dp)
                    .height(18.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(OwnerQuickActionSurface)
            )
        }
    }
}
