package id.dagara.app.ui.produk.detail

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.media.ImageSize
import id.dagara.app.data.model.ProductStock
import id.dagara.app.ui.keuangan.shared.ListCard
import id.dagara.app.ui.produk.ProdukIcons
import id.dagara.app.ui.produk.produkTextStyle
import id.dagara.app.ui.products.components.ProductPhotoThumbnail
import id.dagara.app.ui.theme.DagaraColorTokens

private fun DetailTone.color(colors: DagaraColorTokens): Color = when (this) {
    DetailTone.NORMAL -> colors.teks
    DetailTone.MUTED -> colors.teksKedua
    DetailTone.WARNING -> colors.kuning
    DetailTone.DANGER -> colors.merah
}

/** Foto produk, atau kotak ikon bila belum ada foto. Foto bisa diketuk bila [onPhotoClick] diisi. */
@Composable
internal fun ProdukTile(
    photoUrl: String?,
    isLarge: Boolean,
    colors: DagaraColorTokens,
    onPhotoClick: (() -> Unit)? = null,
) {
    val hasPhoto = !photoUrl.isNullOrBlank()
    Box(
        modifier = Modifier
            .size(if (isLarge) 56.dp else 44.dp)
            .clip(RoundedCornerShape(if (isLarge) 14.dp else 12.dp))
            .background(colors.disentuh)
            .then(
                if (hasPhoto && onPhotoClick != null) {
                    Modifier
                        .clickable(role = Role.Button, onClickLabel = "Perbesar foto", onClick = onPhotoClick)
                        .semantics { contentDescription = "Foto produk" }
                } else {
                    Modifier
                },
            )
            .testTag("detail-produk-foto"),
        contentAlignment = Alignment.Center,
    ) {
        ProductPhotoThumbnail(
            photoUrl = photoUrl,
            imageSize = ImageSize.FULL,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            fallback = {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = ProdukIcons.Box,
                        contentDescription = null,
                        tint = colors.teksKedua,
                        modifier = Modifier.size(if (isLarge) 26.dp else 20.dp),
                    )
                }
            },
        )
    }
}

@Composable
internal fun DetailIdentity(
    product: ProductStock,
    isActive: Boolean,
    colors: DagaraColorTokens,
    onPhotoClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ProdukTile(photoUrl = product.photoUrl, isLarge = true, colors = colors, onPhotoClick = onPhotoClick)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = product.productName,
                style = produkTextStyle(17.sp, 24.sp, FontWeight.Bold, colors.teks),
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = listOf(product.sku, product.categoryName).filter(String::isNotBlank).joinToString(" · "),
                style = produkTextStyle(13.sp, 18.sp, color = colors.teksKedua),
            )
            if (!isActive) {
                Text(
                    text = "Nonaktif, tidak tampil di kasir",
                    style = produkTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teksKedua),
                    modifier = Modifier.testTag("detail-produk-nonaktif"),
                )
            }
        }
    }
}

@Composable
internal fun DetailHeroCard(hero: DetailHero, isTablet: Boolean, colors: DagaraColorTokens) {
    ListCard(colors = colors, modifier = Modifier.testTag("detail-produk-ringkasan")) {
        Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            HeroCell(hero.priceLabel, hero.price, "", hero.priceNote, hero.priceNoteTone, isTablet, colors, Modifier.weight(1f))
            VerticalLine(colors)
            HeroCell("Stok", hero.quantity, hero.unit, hero.stockNote, hero.stockTone, isTablet, colors, Modifier.weight(1f))
        }
    }
}

@Composable
private fun HeroCell(
    label: String,
    value: String,
    unit: String,
    note: String?,
    noteTone: DetailTone,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    modifier: Modifier,
) {
    Column(
        modifier = modifier
            .semantics(mergeDescendants = true) {}
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            style = produkTextStyle(13.sp, 18.sp, color = colors.teksKedua),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Row(modifier = Modifier.padding(top = 2.dp)) {
            Text(
                text = value,
                style = produkTextStyle(
                    fontSize = if (isTablet) 28.sp else 22.sp,
                    lineHeight = if (isTablet) 36.sp else 30.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.teks,
                    letterSpacing = (-0.2).sp,
                    tabularNumbers = true,
                ),
                // Angka tidak pernah dipotong; harga panjang atau huruf besar turun ke baris kedua.
                modifier = Modifier.weight(1f, fill = false).alignByBaseline(),
            )
            if (unit.isNotEmpty()) {
                Text(
                    text = unit,
                    style = produkTextStyle(14.sp, 20.sp, FontWeight.Medium, colors.teksKedua),
                    maxLines = 1,
                    modifier = Modifier.padding(start = 4.dp).alignByBaseline(),
                )
            }
        }
        if (note != null) {
            val emphasized = noteTone != DetailTone.MUTED
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (emphasized) {
                    Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(noteTone.color(colors)))
                }
                Text(
                    text = note,
                    style = produkTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = if (emphasized) FontWeight.SemiBold else FontWeight.Normal,
                        color = noteTone.color(colors),
                    ),
                )
            }
        }
    }
}

@Composable
private fun VerticalLine(colors: DagaraColorTokens) =
    Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(colors.garis))

internal class DetailAction(val icon: ImageVector, val label: String, val testTag: String, val onClick: () -> Unit)

@Composable
internal fun DetailActionRow(actions: List<DetailAction>, isTablet: Boolean, colors: DagaraColorTokens) {
    // Huruf besar di HP: dua baris dua kolom supaya labelnya tidak terbelah.
    val columns = if (!isTablet && LocalDensity.current.fontScale > 1.15f) 2 else actions.size
    ListCard(colors = colors) {
        actions.chunked(columns).forEachIndexed { rowIndex, rowActions ->
            if (rowIndex > 0) HorizontalDivider(thickness = 1.dp, color = colors.garis)
            Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                rowActions.forEachIndexed { index, action ->
                    if (index > 0) VerticalLine(colors)
                    DetailActionButton(action, colors, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun DetailActionButton(action: DetailAction, colors: DagaraColorTokens, modifier: Modifier) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(if (pressed) colors.disentuh else Color.Transparent)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = action.onClick,
            )
            .padding(start = 4.dp, end = 4.dp, top = 14.dp, bottom = 12.dp)
            .testTag(action.testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = action.icon,
            contentDescription = null,
            tint = colors.teksKedua,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = action.label,
            style = produkTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teks),
            textAlign = TextAlign.Center,
        )
    }
}

/** Judul bagian dengan tautan di kanan, lalu kartu berisi [rows]. */
@Composable
internal fun DetailSection(
    title: String,
    rows: List<DetailRow>,
    colors: DagaraColorTokens,
    linkLabel: String? = null,
    linkEnabled: Boolean = true,
    linkTestTag: String = "",
    onLinkClick: () -> Unit = {},
    notes: List<String> = emptyList(),
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        // Tinggi baris mengikuti teks; tautan punya area sentuh 48 tanpa menambah jarak yang terlihat.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
                .height(with(LocalDensity.current) { 18.sp.toDp() }),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = produkTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teksKedua),
                modifier = Modifier.weight(1f).padding(start = 4.dp).semantics { heading() },
            )
            if (linkLabel != null) {
                DetailSectionLink(
                    label = linkLabel,
                    enabled = linkEnabled,
                    colors = colors,
                    onClick = onLinkClick,
                    testTag = linkTestTag,
                )
            }
        }
        ListCard(colors = colors) {
            rows.forEachIndexed { index, row ->
                if (index > 0) {
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), thickness = 1.dp, color = colors.garis)
                }
                DetailRowContent(row = row, colors = colors)
            }
        }
        if (notes.isNotEmpty()) {
            Text(
                text = notes.joinToString(" "),
                style = produkTextStyle(12.sp, 16.sp, color = colors.teksKedua),
                modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp).testTag("detail-produk-keterangan-harga"),
            )
        }
    }
}

@Composable
private fun DetailSectionLink(
    label: String,
    enabled: Boolean,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier
            .requiredHeight(48.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 4.dp)
            .alpha(if (enabled) 1f else 0.5f)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(text = label, style = produkTextStyle(13.sp, 18.sp, FontWeight.Medium, colors.teksKedua))
        Icon(
            imageVector = ProdukIcons.ChevronRight,
            contentDescription = null,
            tint = colors.teksKedua,
            modifier = Modifier.size(16.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailRowContent(row: DetailRow, colors: DagaraColorTokens) {
    // Bila label dan nilai tidak muat sebaris (huruf besar), nilainya turun utuh ke baris berikutnya.
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 16.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = row.label,
            style = produkTextStyle(14.sp, 20.sp, color = colors.teksKedua),
            modifier = Modifier.padding(end = 16.dp).alignByBaseline(),
        )
        Text(
            text = buildAnnotatedString {
                row.struckValue?.let { struck ->
                    withStyle(SpanStyle(color = colors.teksKedua, textDecoration = TextDecoration.LineThrough)) { append(struck) }
                    append("  ")
                }
                append(row.value)
                row.margin?.let { margin ->
                    withStyle(SpanStyle(color = row.marginTone.color(colors), fontSize = 13.sp, fontWeight = FontWeight.Medium)) {
                        append("  $margin")
                    }
                }
            },
            style = produkTextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = if (row.muted) FontWeight.Medium else FontWeight.SemiBold,
                color = if (row.muted) colors.teksKedua else colors.teks,
                tabularNumbers = true,
            ),
            modifier = Modifier.alignByBaseline(),
        )
    }
}

/** Sakelar aktif/nonaktif produk beserta akibatnya. */
@Composable
internal fun ActiveSwitchCard(
    isActive: Boolean,
    enabled: Boolean,
    reduceMotion: Boolean,
    colors: DagaraColorTokens,
    onChange: (Boolean) -> Unit,
) {
    ListCard(colors = colors) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(value = isActive, enabled = enabled, role = Role.Switch, onValueChange = onChange)
                .heightIn(min = 48.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .testTag("detail-produk-sakelar"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "Tampil di kasir", style = produkTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks))
                Text(
                    text = if (isActive) ACTIVE_HINT else INACTIVE_HINT,
                    style = produkTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                )
            }
            val knob by animateDpAsState(
                targetValue = if (isActive) 21.dp else 3.dp,
                animationSpec = if (reduceMotion) snap() else tween(180),
                label = "sakelar",
            )
            Box(
                modifier = Modifier
                    .size(width = 44.dp, height = 26.dp)
                    .alpha(if (enabled) 1f else 0.5f)
                    .clip(CircleShape)
                    .background(if (isActive) colors.tombolHijau else colors.garisHeader),
            ) {
                Box(
                    modifier = Modifier
                        .offset(x = knob, y = 3.dp)
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(colors.teksTombolHijau),
                )
            }
        }
    }
}
