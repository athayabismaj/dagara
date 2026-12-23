package id.dagara.app.ui.produk

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.transaksi.formatCountId

/** Dua kotak terpisah sama tinggi: Produk aktif dan Perlu restok. Angka dari server. */
@Composable
internal fun ProdukSummaryBoxes(
    summary: ProdukSummaryState,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    reduceMotion: Boolean,
    onBoxClick: (ProdukActionId) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .testTag("produk-ringkasan"),
            horizontalArrangement = Arrangement.spacedBy(if (isTablet) 16.dp else 12.dp),
        ) {
            ProdukSummaryBox(
                label = "Produk aktif",
                count = summary.activeCount,
                caption = activeCaption(summary),
                showDot = false,
                loading = summary.showSkeleton,
                isTablet = isTablet,
                colors = colors,
                reduceMotion = reduceMotion,
                onClick = { onBoxClick(ProdukActionId.PRODUCTS) },
                modifier = Modifier.weight(1f).testTag("produk-ringkasan-aktif"),
            )
            ProdukSummaryBox(
                label = "Perlu restok",
                count = summary.restockCount,
                caption = restockCaption(summary),
                showDot = (summary.restockCount ?: 0L) > 0L,
                loading = summary.showSkeleton,
                isTablet = isTablet,
                colors = colors,
                reduceMotion = reduceMotion,
                onClick = { onBoxClick(restockBoxTarget(summary.restockCount)) },
                modifier = Modifier.weight(1f).testTag("produk-ringkasan-restok"),
            )
        }
        if (summary.dataAsOf != null) {
            Text(
                text = summary.dataAsOf,
                style = produkTextStyle(fontSize = 12.sp, lineHeight = 16.sp, color = colors.teksKedua),
                modifier = Modifier.padding(top = 8.dp).testTag("produk-data-per"),
            )
        }
    }
}

@Composable
private fun ProdukSummaryBox(
    label: String,
    count: Long?,
    caption: String,
    showDot: Boolean,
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
    val shape = RoundedCornerShape(ProdukDimens.sudutKartu)
    Surface(
        color = if (pressed) colors.disentuh else colors.permukaan,
        shape = shape,
        border = BorderStroke(1.dp, colors.garis),
        shadowElevation = if (colors.isDark) 0.dp else 1.dp,
        modifier = modifier
            .fillMaxHeight()
            .clip(shape)
            .clickable(interactionSource = interactionSource, indication = null, role = Role.Button, onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
            },
    ) {
        Column(
            modifier = Modifier.padding(
                start = if (isTablet) 20.dp else 16.dp,
                end = if (isTablet) 20.dp else 16.dp,
                top = if (isTablet) 18.dp else 14.dp,
                bottom = if (isTablet) 20.dp else 16.dp,
            ),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (showDot) {
                    Box(
                        modifier = Modifier
                            .size(ProdukDimens.titikStatus)
                            .clip(CircleShape)
                            .background(colors.merah)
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
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            if (loading) {
                Spacer(modifier = Modifier.height(2.dp))
                ProdukSkeleton(colors = colors, reduceMotion = reduceMotion)
                Spacer(modifier = Modifier.height(if (isTablet) 6.dp else 2.dp))
            } else {
                Row {
                    Text(
                        text = count?.let(::formatCountId) ?: "—",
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
            Text(
                text = caption,
                style = produkTextStyle(fontSize = 12.sp, lineHeight = 16.sp, color = colors.teksKedua),
                modifier = Modifier.padding(top = 4.dp),
            )
        }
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
        ProdukSummaryBoxes(sampleProdukUiState().summary, false, LightDagaraColors, reduceMotion = true, onBoxClick = {})
    }
}

@Preview(name = "Ringkasan Produk - gelap, memuat", widthDp = 390)
@Composable
internal fun ProdukSummaryDarkLoadingPreview() {
    Box(modifier = Modifier.background(DarkDagaraColors.latar).padding(16.dp)) {
        ProdukSummaryBoxes(ProdukSummaryState(), false, DarkDagaraColors, reduceMotion = true, onBoxClick = {})
    }
}
