package id.dagara.app.ui.kategorisatuan.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.kategorisatuan.KategoriSatuanDimens
import id.dagara.app.ui.kategorisatuan.KategoriSatuanIcons
import id.dagara.app.ui.kategorisatuan.KategoriSatuanItem
import id.dagara.app.ui.kategorisatuan.KategoriSatuanTab
import id.dagara.app.ui.kategorisatuan.kategoriSatuanMatchRange
import id.dagara.app.ui.kategorisatuan.kategoriSatuanRowLabel
import id.dagara.app.ui.kategorisatuan.kategoriSatuanUsageText
import id.dagara.app.ui.settings.profileTextStyle
import id.dagara.app.ui.theme.DagaraColorTokens

/**
 * Potongan kartu daftar: latar kartu, garis 1 `garis`, sudut 12 hanya di potongan pertama/terakhir.
 * Garis atas potongan berikutnya sekaligus menjadi garis antarbaris, jadi tidak ada garis dobel.
 */
internal fun Modifier.kategoriSatuanCardSegment(
    isFirst: Boolean,
    isLast: Boolean,
    colors: DagaraColorTokens,
    background: Color = colors.permukaan,
    overlay: () -> Color = { Color.Transparent },
): Modifier {
    val radius = KategoriSatuanDimens.cardCorner
    val shape = RoundedCornerShape(
        topStart = if (isFirst) radius else 0.dp,
        topEnd = if (isFirst) radius else 0.dp,
        bottomStart = if (isLast) radius else 0.dp,
        bottomEnd = if (isLast) radius else 0.dp,
    )
    // Potongan hanya saat menggambar (bukan Modifier.clip) supaya area sentuh tetap persegi penuh.
    return this.drawWithContent {
        val clip = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithContent)) }
        val stroke = 1.dp.toPx()
        val r = radius.toPx()
        val half = stroke / 2f
        // Potongan yang bukan terakhir: tepi bawah digambar di luar area sehingga terpotong.
        val bottom = if (isLast) size.height - half else size.height + stroke * 2
        val border = Path().apply {
            addRoundRect(
                RoundRect(
                    left = half,
                    top = half,
                    right = size.width - half,
                    bottom = bottom,
                    topLeftCornerRadius = if (isFirst) CornerRadius(r - half) else CornerRadius.Zero,
                    topRightCornerRadius = if (isFirst) CornerRadius(r - half) else CornerRadius.Zero,
                    bottomLeftCornerRadius = if (isLast) CornerRadius(r - half) else CornerRadius.Zero,
                    bottomRightCornerRadius = if (isLast) CornerRadius(r - half) else CornerRadius.Zero,
                )
            )
        }
        clipPath(clip) {
            drawRect(background)
            val tint = overlay()
            if (tint.alpha > 0f) drawRect(tint)
            this@drawWithContent.drawContent()
            drawPath(border, color = colors.garis, style = Stroke(width = stroke))
        }
    }
}

/** Label di atas kartu: "Semua kategori" · "A–Z", "3 dari 12 kategori", atau "Memuat kategori…". */
@Composable
internal fun KategoriSatuanListLabel(
    left: String,
    right: String?,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
            .testTag("kategori-satuan-list-label"),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = left,
            style = profileTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teksKedua),
            modifier = Modifier
                .weight(1f)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
        if (right != null) {
            Text(text = right, style = profileTextStyle(13.sp, 18.sp, FontWeight.Normal, colors.teksKedua))
        }
    }
}

/** Baris judul kolom tabel tablet: Nama, Singkatan (satuan saja), Dipakai di (bila server mengirim jumlah). */
@Composable
internal fun KategoriSatuanTableHeader(
    tab: KategoriSatuanTab,
    showUsage: Boolean,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
) {
    val style = profileTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teksKedua)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .kategoriSatuanCardSegment(isFirst = true, isLast = false, colors = colors, background = colors.kakiKartu)
            .height(KategoriSatuanDimens.tableHeader)
            .padding(start = 20.dp, end = 16.dp)
            .clearAndSetSemantics { }
            .testTag("kategori-satuan-table-header"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(text = "Nama", style = style, modifier = Modifier.weight(1f))
        if (tab == KategoriSatuanTab.SATUAN) {
            Text(text = "Singkatan", style = style, modifier = Modifier.width(KategoriSatuanDimens.symbolColumn))
        }
        if (showUsage) {
            Text(text = "Dipakai di", style = style, modifier = Modifier.width(KategoriSatuanDimens.usageColumn))
        }
        Spacer(modifier = Modifier.width(KategoriSatuanDimens.chevron))
    }
}

/**
 * Satu baris daftar. HP: nama lalu baris kedua (kategori "24 produk" / "Belum dipakai", satuan "kg · 18 produk").
 * Tablet: kolom Nama, Singkatan, dan Dipakai di ([showUsageColumn]).
 * [highlightNonce] berubah saat baris baru/diubah: latar `nyalaBarisBaru` lalu memudar 2,4 detik.
 */
@Composable
internal fun KategoriSatuanRow(
    item: KategoriSatuanItem,
    query: String,
    isTablet: Boolean,
    isFirst: Boolean,
    isLast: Boolean,
    highlightNonce: Long?,
    reduceMotion: Boolean,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showUsageColumn: Boolean = item.productCount != null,
    onHighlightFinished: () -> Unit = {},
) {
    val usage = kategoriSatuanUsageText(item.productCount)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val glow = remember { Animatable(0f) }
    LaunchedEffect(highlightNonce) {
        if (highlightNonce == null) return@LaunchedEffect
        if (reduceMotion) {
            glow.snapTo(0f)
        } else {
            glow.snapTo(1f)
            glow.animateTo(
                targetValue = 0f,
                animationSpec = keyframes {
                    durationMillis = 2_400
                    1f at 960 using LinearEasing
                    0f at 2_400
                },
            )
        }
        onHighlightFinished()
    }
    val background = when {
        pressed -> colors.disentuh
        else -> colors.permukaan
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .kategoriSatuanCardSegment(
                isFirst = isFirst,
                isLast = isLast,
                colors = colors,
                background = background,
                overlay = { colors.nyalaBarisBaru.copy(alpha = colors.nyalaBarisBaru.alpha * glow.value) },
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics(mergeDescendants = true) { contentDescription = kategoriSatuanRowLabel(item) }
            .testTag("kategori-satuan-row-${item.id}"),
    ) {
        if (isTablet) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = KategoriSatuanDimens.rowTabletMin)
                    .padding(start = 20.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                HighlightedText(
                    text = item.name,
                    query = query,
                    style = profileTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks),
                    underline = colors.tautan,
                    modifier = Modifier.weight(1f),
                )
                if (item.symbol != null) {
                    HighlightedText(
                        text = item.symbol,
                        query = query,
                        style = profileTextStyle(14.sp, 20.sp, FontWeight.SemiBold, colors.teks),
                        underline = colors.tautan,
                        modifier = Modifier.width(KategoriSatuanDimens.symbolColumn),
                    )
                }
                if (showUsageColumn) {
                    Text(
                        text = usage.orEmpty(),
                        style = profileTextStyle(14.sp, 20.sp, FontWeight.Normal, colors.teksKedua),
                        modifier = Modifier
                            .width(KategoriSatuanDimens.usageColumn)
                            .testTag("kategori-satuan-usage-${item.id}"),
                    )
                }
                ChevronIcon(colors)
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = KategoriSatuanDimens.rowPhoneMin)
                    .padding(start = 16.dp, top = 11.dp, end = 12.dp, bottom = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    HighlightedText(
                        text = item.name,
                        query = query,
                        style = profileTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks),
                        underline = colors.tautan,
                    )
                    if (item.symbol != null) {
                        Spacer(modifier = Modifier.height(2.dp))
                        // Singkatan ditulis utuh seperti diketik, tidak pernah dipotong; lalu " · 18 produk".
                        HighlightedText(
                            text = item.symbol,
                            query = query,
                            style = profileTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teks),
                            underline = colors.tautan,
                            suffix = usage?.let { " · $it" },
                            suffixStyle = SpanStyle(color = colors.teksKedua, fontWeight = FontWeight.Normal),
                            modifier = Modifier.testTag("kategori-satuan-subline-${item.id}"),
                        )
                    } else if (usage != null) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = usage,
                            style = profileTextStyle(13.sp, 18.sp, FontWeight.Normal, colors.teksKedua),
                            modifier = Modifier.testTag("kategori-satuan-subline-${item.id}"),
                        )
                    }
                }
                ChevronIcon(colors)
            }
        }
    }
}

@Composable
private fun ChevronIcon(colors: DagaraColorTokens) {
    Icon(
        imageVector = KategoriSatuanIcons.Chevron,
        contentDescription = null,
        tint = colors.teksKedua,
        modifier = Modifier.size(KategoriSatuanDimens.chevron),
    )
}

/**
 * Teks dengan bagian yang cocok digarisbawahi: tebal 2, warna `tautan`, jarak 3 dari garis dasar.
 * [suffix] (mis. " · 18 produk") ditulis sesudah [text] dengan [suffixStyle] dan tidak ikut dicocokkan.
 */
@Composable
internal fun HighlightedText(
    text: String,
    query: String,
    style: TextStyle,
    underline: Color,
    modifier: Modifier = Modifier,
    suffix: String? = null,
    suffixStyle: SpanStyle? = null,
) {
    val range = remember(text, query) { kategoriSatuanMatchRange(text, query) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val content = remember(text, suffix, suffixStyle) {
        buildAnnotatedString {
            append(text)
            if (!suffix.isNullOrEmpty()) {
                if (suffixStyle != null) withStyle(suffixStyle) { append(suffix) } else append(suffix)
            }
        }
    }
    Text(
        text = content,
        style = style,
        onTextLayout = { layout = it },
        modifier = modifier.drawBehind {
            val result = layout ?: return@drawBehind
            val match = range ?: return@drawBehind
            val end = match.last + 1
            val thickness = 2.dp.toPx()
            val gap = 3.dp.toPx()
            val firstLine = result.getLineForOffset(match.first)
            val lastLine = result.getLineForOffset((end - 1).coerceAtLeast(match.first))
            for (line in firstLine..lastLine) {
                val startOffset = maxOf(match.first, result.getLineStart(line))
                val endOffset = minOf(end, result.getLineEnd(line, visibleEnd = true))
                if (endOffset <= startOffset) continue
                val x1 = result.getHorizontalPosition(startOffset, usePrimaryDirection = true)
                val x2 = result.getHorizontalPosition(endOffset, usePrimaryDirection = true)
                val y = result.getLineBaseline(line) + gap
                drawRect(
                    color = underline,
                    topLeft = Offset(minOf(x1, x2), y),
                    size = Size(kotlin.math.abs(x2 - x1), thickness),
                )
            }
        },
    )
}

/** Kerangka memuat: 6 baris; HP dua garis berdenyut, tablet satu garis. */
@Composable
internal fun KategoriSatuanSkeletonRow(
    index: Int,
    isTablet: Boolean,
    isFirst: Boolean,
    isLast: Boolean,
    reduceMotion: Boolean,
    colors: DagaraColorTokens,
) {
    val widths = listOf(0.46f, 0.38f, 0.58f, 0.34f, 0.50f, 0.42f)
    val alpha = if (reduceMotion) {
        1f
    } else {
        val transition = rememberInfiniteTransition(label = "kategori_satuan_skeleton")
        val value by transition.animateFloat(
            initialValue = 1f,
            targetValue = 0.45f,
            animationSpec = infiniteRepeatable(tween(1_200), RepeatMode.Reverse),
            label = "kategori_satuan_skeleton_alpha",
        )
        value
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .kategoriSatuanCardSegment(isFirst = isFirst, isLast = isLast, colors = colors)
            .heightIn(min = if (isTablet) KategoriSatuanDimens.rowTabletMin else KategoriSatuanDimens.rowPhoneMin)
            .padding(
                start = if (isTablet) 20.dp else 16.dp,
                end = if (isTablet) 16.dp else 12.dp,
                top = if (isTablet) 8.dp else 11.dp,
                bottom = if (isTablet) 8.dp else 11.dp,
            )
            .testTag("kategori-satuan-skeleton-$index"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f).graphicsLayer { this.alpha = alpha }) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(widths[index % widths.size])
                    .height(12.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(colors.kerangkaMemuat),
            )
            if (!isTablet) {
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.30f)
                        .height(10.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.kerangkaMemuat),
                )
            }
        }
        Spacer(modifier = Modifier.width(KategoriSatuanDimens.chevron))
    }
}
