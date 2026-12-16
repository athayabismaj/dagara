package id.dagara.app.ui.auth

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import id.dagara.app.R
import id.dagara.app.ui.common.AppBranding
import id.dagara.app.ui.theme.DagaraColorTokens

private val NotaFrontBg = Color(0xFFF4F1EA)
private val NotaFrontFlap = Color(0xFFD9D1BF)
private val NotaBarLight = Color(0xFFCFC7B5)
private val NotaBarDark = Color(0xFFB9B09C)
private val NotaAmber = Color(0xFFE8A33D)
private val NotaInk = Color(0xFF12382B)
private val NotaGreen = Color(0xFF1F6B52)

@Composable
internal fun AuthBrandPanel(
    headline: String,
    isPortraitBand: Boolean,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .background(colors.panelMerek)
            .clipToBounds()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            if (isPortraitBand) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 48.dp, vertical = 28.dp)
                ) {
                    val notaScale = (maxHeight / 280.dp).coerceIn(0.68f, 0.92f)
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(32.dp),
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.dagara_logo_putih),
                                contentDescription = AppBranding.PRODUCT_NAME,
                                contentScale = ContentScale.Fit,
                                colorFilter = ColorFilter.tint(colors.teksPanelMerek),
                                modifier = Modifier
                                    .height(34.dp)
                                    .aspectRatio(456.02f / 103.38f),
                            )
                            Text(
                                text = headline,
                                style = loginTextStyle(
                                    fontSize = 28.sp,
                                    lineHeight = 36.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.teksPanelMerek,
                                    letterSpacing = (-0.02).em,
                                ),
                                modifier = Modifier.widthIn(max = 360.dp),
                            )
                        }

                        Box(
                            modifier = Modifier
                                .width(280.dp)
                                .fillMaxHeight(),
                            contentAlignment = Alignment.Center,
                        ) {
                            NotaIllustration(
                                colors = colors,
                                modifier = Modifier.graphicsLayer {
                                    scaleX = notaScale
                                    scaleY = notaScale
                                }
                            )
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 52.dp, vertical = 44.dp),
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.dagara_logo_putih),
                        contentDescription = AppBranding.PRODUCT_NAME,
                        contentScale = ContentScale.Fit,
                        colorFilter = ColorFilter.tint(colors.teksPanelMerek),
                        modifier = Modifier
                            .height(34.dp)
                            .aspectRatio(456.02f / 103.38f),
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        NotaIllustration(colors = colors)
                    }

                    Text(
                        text = headline,
                        style = loginTextStyle(
                            fontSize = 32.sp,
                            lineHeight = 40.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.teksPanelMerek,
                            letterSpacing = (-0.02).em,
                        ),
                        modifier = Modifier.widthIn(max = 340.dp),
                    )
                }
            }
        }

        if (colors.isDark) {
            Box(
                modifier = if (isPortraitBand) {
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(colors.garisPanelMerek)
                } else {
                    Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight()
                        .width(1.dp)
                        .background(colors.garisPanelMerek)
                }
            )
        }
    }
}

/**
 * Ilustrasi dua kartu nota khas Dagara yang digambar murni dengan Compose Canvas & Path.
 */
@Composable
internal fun NotaIllustration(
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.size(width = 290.dp, height = 256.dp),
        contentAlignment = Alignment.Center,
    ) {
        // Kartu belakang (terang #2C7C61, gelap #2A2A2A, miring +7°, geser kanan atas)
        NotaCardBase(
            backgroundColor = colors.notaBelakang,
            flapColor = colors.notaBelakangLipatan,
            modifier = Modifier
                .width(250.dp)
                .height(236.dp)
                .offset(x = 24.dp, y = (-8).dp)
                .graphicsLayer { rotationZ = 7f },
        ) {}

        // Kartu depan (Kertas #F4F1EA, miring -5°)
        NotaCardBase(
            backgroundColor = NotaFrontBg,
            flapColor = NotaFrontFlap,
            modifier = Modifier
                .width(250.dp)
                .graphicsLayer { rotationZ = -5f },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, top = 58.dp, end = 24.dp, bottom = 24.dp),
            ) {
                Text(
                    text = "Nota penjualan",
                    style = loginTextStyle(
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = NotaGreen,
                        letterSpacing = 0.01.em,
                    ),
                )
                Spacer(modifier = Modifier.height(10.dp))
                NotaPlaceholderRow(leftFraction = 0.52f, rightFraction = 0.20f)
                NotaPlaceholderRow(leftFraction = 0.40f, rightFraction = 0.16f)
                NotaPlaceholderRow(leftFraction = 0.58f, rightFraction = 0.22f)
                NotaPlaceholderRow(leftFraction = 0.34f, rightFraction = 0.14f)

                Spacer(modifier = Modifier.height(12.dp))
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                ) {
                    drawLine(
                        color = NotaBarLight,
                        start = Offset(0f, size.height / 2f),
                        end = Offset(size.width, size.height / 2f),
                        strokeWidth = 2.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(
                            intervals = floatArrayOf(5.dp.toPx(), 4.dp.toPx()),
                            phase = 0f,
                        ),
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Total",
                        style = loginTextStyle(
                            fontSize = 14.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = NotaInk,
                        ),
                    )
                    Box(
                        modifier = Modifier
                            .size(width = 86.dp, height = 12.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(NotaAmber),
                    )
                }
            }
        }
    }
}

@Composable
private fun NotaCardBase(
    backgroundColor: Color,
    flapColor: Color,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(modifier = modifier) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            val cut = 48.dp.toPx().coerceAtMost(w * 0.4f).coerceAtMost(h * 0.4f)
            val r = 12.dp.toPx()

            val cardPath = Path().apply {
                moveTo(cut, 0f)
                lineTo(w - r, 0f)
                quadraticTo(w, 0f, w, r)
                lineTo(w, h - r)
                quadraticTo(w, h, w - r, h)
                lineTo(r, h)
                quadraticTo(0f, h, 0f, h - r)
                lineTo(0f, cut)
                close()
            }
            drawPath(path = cardPath, color = backgroundColor, style = Fill)

            val flapSize = 42.dp.toPx().coerceAtMost(cut)
            val flapRadius = 4.dp.toPx()
            val flapPath = Path().apply {
                moveTo(flapSize, 0f)
                lineTo(0f, flapSize)
                lineTo(flapSize - flapRadius, flapSize)
                quadraticTo(flapSize, flapSize, flapSize, flapSize - flapRadius)
                close()
            }
            drawPath(path = flapPath, color = flapColor, style = Fill)
        }
        content()
    }
}

@Composable
private fun NotaPlaceholderRow(
    leftFraction: Float,
    rightFraction: Float,
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(22.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        val barHeight = 8.dp
        val leftWidth = maxWidth * leftFraction
        val rightWidth = maxWidth * rightFraction
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Canvas(modifier = Modifier.size(width = leftWidth, height = barHeight)) {
                drawRoundRect(
                    color = NotaBarLight,
                    size = Size(size.width, size.height),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                )
            }
            Canvas(modifier = Modifier.size(width = rightWidth, height = barHeight)) {
                drawRoundRect(
                    color = NotaBarDark,
                    size = Size(size.width, size.height),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                )
            }
        }
    }
}
