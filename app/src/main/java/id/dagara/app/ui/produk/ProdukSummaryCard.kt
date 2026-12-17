package id.dagara.app.ui.produk

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors

/**
 * Ringkasan 2 sel: Produk aktif | Perlu restok. Satu kartu, dua sel sama lebar dipisah garis 1.
 */
@Composable
internal fun ProdukSummaryCard(
    state: ProdukUiState,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    reduceMotion: Boolean,
    onCellClick: (ProdukActionId) -> Unit,
    modifier: Modifier = Modifier,
) {
    val loading = state.summaryLoading
    ProdukCard(colors = colors, modifier = modifier.testTag("produk-ringkasan")) {
        Row(modifier = Modifier.height(IntrinsicSize.Min)) {
            ProdukSummaryCell(
                label = "Produk aktif",
                count = state.activeProductsCount,
                caption = activeCaption(state),
                dotColor = null,
                loading = loading,
                isTablet = isTablet,
                colors = colors,
                reduceMotion = reduceMotion,
                onClick = { onCellClick(ProdukActionId.PRODUCTS) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("produk-ringkasan-aktif"),
            )
            VerticalDivider(thickness = 1.dp, color = colors.garis)
            val low = state.lowStockCount
            ProdukSummaryCell(
                label = "Perlu restok",
                count = low,
                caption = restockCaption(state),
                dotColor = when {
                    loading || low == null -> null
                    low > 0 -> colors.merah
                    else -> colors.titikAman
                },
                loading = loading,
                isTablet = isTablet,
                colors = colors,
                reduceMotion = reduceMotion,
                onClick = { onCellClick(restockCellTarget(low)) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("produk-ringkasan-restok"),
            )
        }
    }
}

@Composable
private fun ProdukSummaryCell(
    label: String,
    count: Int?,
    caption: String,
    dotColor: Color?,
    loading: Boolean,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    reduceMotion: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val description = summaryCellDescription(label, if (loading) null else count, caption)
    Row(
        modifier = modifier
            .fillMaxHeight()
            .heightIn(min = if (isTablet) ProdukDimens.tinggiSelTablet else ProdukDimens.tinggiSelHP)
            .background(if (pressed) colors.disentuh else Color.Transparent)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
            }
            .padding(
                start = if (isTablet) 24.dp else 16.dp,
                end = if (isTablet) 16.dp else 12.dp,
                top = if (isTablet) 18.dp else 14.dp,
                bottom = if (isTablet) 18.dp else 14.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (dotColor != null) {
                    Box(
                        modifier = Modifier
                            .size(ProdukDimens.titikStatus)
                            .clip(CircleShape)
                            .background(dotColor)
                            .testTag("produk-titik-restok"),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = label,
                    style = produkTextStyle(
                        fontSize = if (isTablet) 14.sp else 13.sp,
                        lineHeight = if (isTablet) 20.sp else 18.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.teksKedua,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            if (loading) {
                Spacer(modifier = Modifier.height(6.dp))
                ProdukSkeleton(colors = colors, reduceMotion = reduceMotion)
                Spacer(modifier = Modifier.height(2.dp))
            } else {
                Row {
                    Text(
                        text = count?.toString() ?: "—",
                        style = produkTextStyle(
                            fontSize = if (isTablet) 28.sp else 24.sp,
                            lineHeight = if (isTablet) 36.sp else 32.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.teks,
                            letterSpacing = (-0.01).em,
                            tabularNumbers = true,
                        ),
                        maxLines = 1,
                        modifier = Modifier.alignByBaseline(),
                    )
                    if (count != null) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "produk",
                            style = produkTextStyle(
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.Medium,
                                color = colors.teksKedua,
                            ),
                            maxLines = 1,
                            modifier = Modifier.alignByBaseline(),
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            // Desain (HTML `.ft`) tidak memotong keterangan; di HP sempit turun ke baris kedua.
            Text(
                text = caption,
                style = produkTextStyle(
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = colors.teksKedua,
                ),
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Icon(
            imageVector = ProdukIcons.ChevronRight,
            contentDescription = null,
            tint = colors.teksKedua,
            modifier = Modifier.size(20.dp),
        )
    }
}

/** Kerangka angka 56 × 28 sudut 8 yang berdenyut (1 -> 0,45, 1,2 detik bolak-balik). */
@Composable
private fun ProdukSkeleton(colors: DagaraColorTokens, reduceMotion: Boolean) {
    val alpha = if (reduceMotion) {
        1f
    } else {
        val transition = rememberInfiniteTransition(label = "produk_kerangka")
        val pulse by transition.animateFloat(
            initialValue = 1f,
            targetValue = 0.45f,
            animationSpec = infiniteRepeatable(tween(durationMillis = 1200), RepeatMode.Reverse),
            label = "produk_kerangka_alpha",
        )
        pulse
    }
    Box(
        modifier = Modifier
            .size(width = ProdukDimens.kerangkaLebar, height = ProdukDimens.kerangkaTinggi)
            .alpha(alpha)
            .clip(RoundedCornerShape(8.dp))
            .background(colors.kerangkaMemuat)
            .testTag("produk-kerangka"),
    )
}

@Preview(name = "Ringkasan Produk - terang", widthDp = 390)
@Composable
internal fun ProdukSummaryLightPreview() {
    Box(modifier = Modifier.background(LightDagaraColors.latar).padding(16.dp)) {
        ProdukSummaryCard(
            state = sampleProdukUiState(),
            isTablet = false,
            colors = LightDagaraColors,
            reduceMotion = true,
            onCellClick = {},
        )
    }
}

@Preview(name = "Ringkasan Produk - gelap, memuat", widthDp = 390)
@Composable
internal fun ProdukSummaryDarkLoadingPreview() {
    Box(modifier = Modifier.background(DarkDagaraColors.latar).padding(16.dp)) {
        ProdukSummaryCard(
            state = sampleProdukUiState().copy(activeProductsCount = null, lowStockCount = null, loading = true),
            isTablet = false,
            colors = DarkDagaraColors,
            reduceMotion = true,
            onCellClick = {},
        )
    }
}
