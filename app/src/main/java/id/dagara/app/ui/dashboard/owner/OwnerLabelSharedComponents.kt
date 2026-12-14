package id.dagara.app.ui.dashboard.owner

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import id.dagara.app.data.printer.PriceTagPrintHelper
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.ChipBg
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.OwnerBorder
import id.dagara.app.ui.theme.OwnerDivider
import id.dagara.app.ui.theme.Placeholder
import id.dagara.app.ui.theme.SurfaceWhite
import java.math.BigDecimal

private val DashedStickerBorderColor = Color(0xFFC9D0CC)

internal enum class BatchLabelContentMode(
    val shortLabel: String,
    val showPrice: Boolean
) {
    PRICE_TAG(shortLabel = "Harga + barcode", showPrice = true),
    BARCODE_ONLY(shortLabel = "Barcode + SKU", showPrice = false)
}

/**
 * Pemilih format isi stiker label bersama untuk modal Label massal dan Cetak label satuan.
 */
@Composable
internal fun OwnerLabelFormatSegmentedRow(
    labelMode: BatchLabelContentMode,
    onModeChange: (BatchLabelContentMode) -> Unit,
    tagPrefix: String = "batch-label",
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        BatchLabelContentMode.entries.forEach { mode ->
            val selected = labelMode == mode
            val shape = RoundedCornerShape(10.dp)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(38.dp)
                    .clip(shape)
                    .background(SurfaceWhite)
                    .border(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) Brand else OwnerBorder,
                        shape = shape
                    )
                    .selectable(
                        selected = selected,
                        onClick = { onModeChange(mode) },
                        role = Role.Tab,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    )
                    .testTag("$tagPrefix-mode-${mode.name.lowercase()}"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = mode.shortLabel,
                    style = ownerTextStyle(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selected) Brand else Ink
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Kartu pratinjau stiker label harga & barcode 1D bergaris putus-putus bergaya Owner.
 */
@Composable
internal fun OwnerLabelStickerPreviewCard(
    productName: String,
    code: String,
    price: BigDecimal,
    unitName: String,
    storeName: String,
    showPrice: Boolean,
    tagPrefix: String = "batch-label",
    canCyclePreview: Boolean = false,
    onCyclePreview: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val resolvedCode = code.ifBlank { "000000" }
    val barcodeBitmap = remember(resolvedCode) {
        PriceTagPrintHelper.generateCode128Bitmap(resolvedCode, widthPx = 360, heightPx = 72)
            ?.let(::trimBarcodeHorizontalQuietZone)
    }
    val resolvedUnit = unitName.ifBlank { "pcs" }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("$tagPrefix-preview-card"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "Pratinjau",
            style = ownerTextStyle(
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Medium,
                color = Muted
            )
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(SurfaceWhite)
                .drawBehind {
                    val strokeWidthPx = 1.dp.toPx()
                    val dashOnPx = 5.dp.toPx()
                    val dashOffPx = 4.dp.toPx()
                    val radiusPx = 12.dp.toPx()
                    drawRoundRect(
                        color = DashedStickerBorderColor,
                        cornerRadius = CornerRadius(radiusPx, radiusPx),
                        style = Stroke(
                            width = strokeWidthPx,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(dashOnPx, dashOffPx), 0f)
                        )
                    )
                }
                .then(
                    if (canCyclePreview) {
                        Modifier
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Button,
                                onClick = onCyclePreview
                            )
                            .semantics { contentDescription = "Ganti pratinjau label" }
                    } else {
                        Modifier
                    }
                )
                .testTag("$tagPrefix-preview-box")
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = productName,
                        style = ownerTextStyle(
                            fontSize = 16.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Ink
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp)
                            .testTag("$tagPrefix-preview-name")
                    )
                    if (storeName.isNotBlank()) {
                        Text(
                            text = storeName.trim().uppercase(),
                            style = ownerTextStyle(
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Muted,
                                letterSpacing = 0.06.em
                            ),
                            maxLines = 1
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp)
                    ) {
                        if (barcodeBitmap != null) {
                            Image(
                                bitmap = barcodeBitmap.asImageBitmap(),
                                contentDescription = "Pratinjau Barcode",
                                contentScale = ContentScale.FillBounds,
                                modifier = Modifier
                                    .widthIn(max = 200.dp)
                                    .fillMaxWidth()
                                    .height(38.dp)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .widthIn(max = 200.dp)
                                    .fillMaxWidth()
                                    .height(38.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(ChipBg),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "|||| || ||| ||||",
                                    style = ownerTextStyle(
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Ink
                                    )
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = resolvedCode,
                            style = ownerTextStyle(
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                color = Muted,
                                letterSpacing = 0.04.em,
                                tabularNumbers = true
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (showPrice) {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = formatRupiahWhole(price),
                                style = ownerTextStyle(
                                    fontSize = 20.sp,
                                    lineHeight = 26.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Brand,
                                    tabularNumbers = true
                                ),
                                maxLines = 1,
                                modifier = Modifier.testTag("$tagPrefix-preview-price")
                            )
                            Text(
                                text = "/ ${resolvedUnit.lowercase()}",
                                style = ownerTextStyle(
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    color = Muted
                                ),
                                maxLines = 1
                            )
                        }
                    } else {
                        Text(
                            text = resolvedUnit,
                            style = ownerTextStyle(
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                fontWeight = FontWeight.Medium,
                                color = Muted
                            ),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

/**
 * Footer aksi ganda bersama untuk cetak PDF A4 dan printer thermal.
 */
@Composable
internal fun OwnerLabelPrintFooter(
    isTablet: Boolean,
    enabled: Boolean,
    isPrinting: Boolean,
    thermalLabel: String,
    onPrintPdf: () -> Unit,
    onPrintThermal: () -> Unit,
    tagPrefix: String = "batch-label"
) {
    val startEndPadding = if (isTablet) 24.dp else 20.dp
    val buttonShape = RoundedCornerShape(16.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(SurfaceWhite)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(OwnerDivider)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (isTablet) Modifier else Modifier.navigationBarsPadding())
                .padding(start = startEndPadding, top = 14.dp, end = startEndPadding, bottom = 22.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .clip(buttonShape)
                    .background(SurfaceWhite)
                    .border(
                        width = 1.dp,
                        color = if (enabled) OwnerBorder else OwnerDivider,
                        shape = buttonShape
                    )
                    .then(
                        if (enabled) {
                            Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Button,
                                onClick = onPrintPdf
                            )
                        } else {
                            Modifier
                        }
                    )
                    .testTag("$tagPrefix-pdf"),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OwnerVectorIcon(
                        imageVector = OwnerIcons.DocumentReport,
                        tint = if (enabled) Ink else Placeholder,
                        size = 20.dp
                    )
                    Text(
                        text = "PDF A4",
                        style = ownerTextStyle(
                            fontSize = 16.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (enabled) Ink else Placeholder
                        ),
                        maxLines = 1
                    )
                }
            }

            Box(
                modifier = Modifier
                    .weight(1.4f)
                    .height(52.dp)
                    .clip(buttonShape)
                    .background(if (enabled) Brand else ChipBg)
                    .then(
                        if (enabled) {
                            Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Button,
                                onClick = onPrintThermal
                            )
                        } else {
                            Modifier
                        }
                    )
                    .testTag("$tagPrefix-thermal"),
                contentAlignment = Alignment.Center
            ) {
                if (isPrinting) {
                    CircularProgressIndicator(
                        color = OnBrand,
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OwnerVectorIcon(
                            imageVector = OwnerIcons.Printer,
                            tint = if (enabled) OnBrand else Placeholder,
                            size = 20.dp
                        )
                        Text(
                            text = thermalLabel,
                            style = ownerTextStyle(
                                fontSize = 16.sp,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (enabled) OnBrand else Placeholder,
                                tabularNumbers = true
                            ),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

internal fun trimBarcodeHorizontalQuietZone(bitmap: Bitmap): Bitmap {
    val width = bitmap.width
    val height = bitmap.height
    if (width <= 2 || height <= 0) return bitmap
    val sampleY = height / 2
    var left = 0
    while (left < width && bitmap.getPixel(left, sampleY) == AndroidColor.WHITE) {
        left++
    }
    var right = width - 1
    while (right > left && bitmap.getPixel(right, sampleY) == AndroidColor.WHITE) {
        right--
    }
    val croppedWidth = right - left + 1
    return if (croppedWidth in 1 until width) {
        Bitmap.createBitmap(bitmap, left, 0, croppedWidth, height)
    } else {
        bitmap
    }
}
