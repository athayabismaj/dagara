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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.OwnerAmberDeep
import id.dagara.app.ui.theme.OwnerAmberMenuInk
import id.dagara.app.ui.theme.OwnerAmberSoft
import id.dagara.app.ui.theme.OwnerAmberWarning
import id.dagara.app.ui.theme.OwnerGreenInk
import id.dagara.app.ui.theme.OwnerHeroGreen
import id.dagara.app.ui.theme.OwnerIconTintSoft
import id.dagara.app.ui.theme.OwnerLine
import id.dagara.app.ui.theme.OwnerOnlineDot
import id.dagara.app.ui.theme.OwnerTabletLine
import id.dagara.app.ui.theme.OwnerTextMuted
import id.dagara.app.ui.theme.OwnerTextPrimary

private val StokChevronColor = Color(0xFF3A3D3B)

@Immutable
internal data class StokMenuRowModel(
    val id: StokActionId,
    val title: String,
    val subtitle: String?,
    val icon: ImageVector,
    val isAmber: Boolean = false
)

@Immutable
internal data class StokMenuGroupModel(
    val title: String,
    val items: List<StokMenuRowModel>
)

internal fun buildStokHeaderStats(
    state: StokUiState,
    onActionClick: (StokActionId) -> Unit
): List<GreenHeaderStatSpec> = listOf(
    GreenHeaderStatSpec(
        label = "Katalog aktif",
        value = if (state.loading) "—" else "${state.totalProductsCount} item"
    ),
    GreenHeaderStatSpec(
        label = "Perlu restok",
        value = if (state.loading) "—" else "${state.lowStockCount} item",
        valueColor = if (!state.loading && state.lowStockCount > 0) OwnerAmberWarning else OnBrand,
        onClick = { onActionClick(StokActionId.PRODUCTS_STOCK) },
        testTag = "stok-stat-low-stock"
    ),
    GreenHeaderStatSpec(
        label = "Status sync",
        value = state.syncStatusText,
        leadingDotColor = if (state.isSyncHealthy) OwnerOnlineDot else OwnerAmberWarning
    )
)

internal fun buildStokMenuGroups(state: StokUiState): List<StokMenuGroupModel> {
    val hasLowStock = state.lowStockCount > 0
    return listOf(
        StokMenuGroupModel(
            title = "Katalog & nilai jual",
            items = listOf(
                StokMenuRowModel(
                    id = StokActionId.PRODUCTS_STOCK,
                    title = "Daftar produk",
                    subtitle = "${state.totalProductsCount} produk aktif",
                    icon = OwnerIcons.Box
                ),
                StokMenuRowModel(
                    id = StokActionId.PRODUCT_PRICES,
                    title = "Harga & margin",
                    subtitle = "Harga jual, HPP, dan margin",
                    icon = OwnerIcons.PriceTag
                )
            )
        ),
        StokMenuGroupModel(
            title = "Audit & kontrol stok",
            items = listOf(
                StokMenuRowModel(
                    id = StokActionId.STOCK_CARD,
                    title = "Kartu stok",
                    subtitle = if (hasLowStock) "${state.lowStockCount} produk di bawah stok minimum" else null,
                    icon = OwnerIcons.StockCard,
                    isAmber = hasLowStock
                ),
                StokMenuRowModel(
                    id = StokActionId.ADJUST_STOCK,
                    title = "Sesuaikan stok",
                    subtitle = "Opname, koreksi, retur, saldo awal",
                    icon = OwnerIcons.SlidersAdjust
                )
            )
        ),
        StokMenuGroupModel(
            title = "Data produk",
            items = listOf(
                StokMenuRowModel(
                    id = StokActionId.CATEGORIES,
                    title = "Kategori produk",
                    subtitle = "${state.totalCategoriesCount} kategori",
                    icon = OwnerIcons.CategoryShapes
                ),
                StokMenuRowModel(
                    id = StokActionId.UNITS,
                    title = "Satuan produk",
                    subtitle = "${state.totalUnitsCount} satuan",
                    icon = OwnerIcons.RulerUnits
                )
            )
        )
    )
}

/**
 * Pill status stok di header hijau (terbuka maupun pinned):
 * - Ada produk di bawah stok minimum: titik kuning `#F6C453` + `"N perlu restok"`
 * - Tidak ada produk perlu restok: titik hijau `#4ADE80` + `"Stok aman"`
 */
@Composable
internal fun StokStatusPill(
    lowStockCount: Int,
    isTablet: Boolean,
    modifier: Modifier = Modifier
) {
    val hasLowStock = lowStockCount > 0
    GreenHeaderStatusPill(
        label = if (hasLowStock) "$lowStockCount perlu restok" else "Stok aman",
        isTablet = isTablet,
        dotColor = if (hasLowStock) OwnerAmberWarning else OwnerOnlineDot,
        modifier = modifier
    )
}

/**
 * Tombol CTA "+ Tambah produk": tinggi 56dp, radius 18dp, latar hijau `#23664C`, teks 16sp SemiBold putih.
 */
@Composable
internal fun StokAddProductButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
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
            .semantics { contentDescription = "Tambah produk" }
            .testTag("stok-primary-add-product"),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OwnerVectorIcon(
            imageVector = OwnerIcons.Plus,
            tint = OnBrand,
            size = 22.dp
        )
        Text(
            text = "Tambah produk",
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
internal fun StokCollapsedHeaderCta(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    GreenHeaderCollapsedActionPill(
        label = "Tambah produk",
        icon = OwnerIcons.Plus,
        contentDescription = "Tambah produk",
        testTag = "stok-collapsed-cta",
        onClick = onClick,
        modifier = modifier
    )
}

/**
 * Seksi daftar menu Stok adaptif:
 * - HP: judul 17sp (padding kiri 21dp), ikon polos 26dp, tinggi baris min 78dp, garis pemisah dari teks (75dp).
 * - Tablet: judul 16sp, ikon 19dp dalam lingkaran 40dp, tinggi baris min 72dp, garis pemisah dari teks (52dp).
 */
@Composable
internal fun StokMenuSection(
    group: StokMenuGroupModel,
    isTablet: Boolean,
    onActionClick: (StokActionId) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = group.title,
            style = ownerTextStyle(
                fontSize = if (isTablet) 16.sp else 17.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.SemiBold,
                color = OwnerTextPrimary
            ),
            modifier = Modifier
                .then(
                    if (isTablet) {
                        Modifier.padding(bottom = 4.dp)
                    } else {
                        Modifier.padding(start = 21.dp, end = 21.dp, bottom = 8.dp)
                    }
                )
                .semantics { heading() }
        )

        group.items.forEachIndexed { index, item ->
            if (index > 0) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = if (isTablet) 52.dp else 75.dp,
                            end = if (isTablet) 0.dp else 21.dp
                        )
                        .height(1.dp)
                        .background(if (isTablet) OwnerTabletLine else OwnerLine)
                )
            }
            StokMenuRow(
                item = item,
                isTablet = isTablet,
                onClick = { onActionClick(item.id) }
            )
        }
    }
}

@Composable
private fun StokMenuRow(
    item: StokMenuRowModel,
    isTablet: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val description = if (item.subtitle != null) "${item.title}, ${item.subtitle}" else item.title
    val phoneTint = if (item.isAmber) OwnerAmberMenuInk else OwnerGreenInk
    val tabletCircleBg = if (item.isAmber) OwnerAmberSoft else OwnerIconTintSoft
    val tabletIconTint = if (item.isAmber) OwnerAmberDeep else OwnerGreenInk

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = if (isTablet) 72.dp else 78.dp)
            .semantics(mergeDescendants = true) { contentDescription = description }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(
                start = if (isTablet) 0.dp else 28.dp,
                end = if (isTablet) 0.dp else 16.dp,
                top = 14.dp,
                bottom = 14.dp
            )
            .testTag("stok-menu-${item.id.name}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isTablet) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(tabletCircleBg),
                contentAlignment = Alignment.Center
            ) {
                OwnerVectorIcon(
                    imageVector = item.icon,
                    tint = tabletIconTint,
                    size = 19.dp
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
        } else {
            OwnerVectorIcon(
                imageVector = item.icon,
                tint = phoneTint,
                size = 26.dp
            )
            Spacer(modifier = Modifier.width(21.dp))
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(if (isTablet) 3.dp else 6.dp)
        ) {
            Text(
                text = item.title,
                style = ownerTextStyle(
                    fontSize = 16.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium,
                    color = OwnerTextPrimary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (item.subtitle != null) {
                Text(
                    text = item.subtitle,
                    style = ownerTextStyle(
                        fontSize = if (isTablet) 13.sp else 14.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Normal,
                        color = OwnerTextMuted,
                        tabularNumbers = true
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        OwnerVectorIcon(
            imageVector = OwnerIcons.ChevronRight,
            tint = StokChevronColor,
            size = if (isTablet) 20.dp else 22.dp
        )
    }
}
