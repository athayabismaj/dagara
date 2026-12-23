package id.dagara.app.ui.dashboard.owner

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import id.dagara.app.data.media.ImageSize
import id.dagara.app.data.model.ProductStock
import id.dagara.app.ui.products.components.ProductPhotoThumbnail
import id.dagara.app.ui.theme.ChipBg
import id.dagara.app.ui.theme.OwnerBorder
import id.dagara.app.ui.theme.SurfaceWhite
import java.math.BigDecimal
import java.math.RoundingMode

internal fun formatProductQtyDisplay(quantity: BigDecimal): String =
    if (quantity.stripTrailingZeros().scale() <= 0) {
        quantity.setScale(0, RoundingMode.HALF_UP).toPlainString()
    } else {
        quantity.stripTrailingZeros().toPlainString()
    }

@Composable
internal fun OwnerProductThumbnail(
    productId: String,
    photoUrl: String?,
    productName: String,
    isActive: Boolean,
    iconTint: Color,
    dotColor: Color,
    statusDescription: String,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    cornerRadius: Dp = 12.dp,
    iconSize: Dp = 22.dp,
    showStatusDot: Boolean = true,
    dotBorderColor: Color = SurfaceWhite
) {
    // Standar katalog & POS memakai kotak bersudut tumpul (rounded square) agar kemasan produk
    // tidak terpotong seperti avatar lingkaran dan tetap sejajar saat memakai placeholder.
    val thumbShape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .size(size)
            .testTag("product-thumbnail-$productId")
            .semantics { contentDescription = statusDescription }
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(thumbShape)
                .background(SurfaceWhite)
                .border(1.dp, OwnerBorder, thumbShape),
            contentAlignment = Alignment.Center
        ) {
            val fallbackIcon: @Composable () -> Unit = {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(ChipBg),
                    contentAlignment = Alignment.Center
                ) {
                    OwnerVectorIcon(
                        imageVector = OwnerIcons.Box,
                        tint = iconTint,
                        size = iconSize
                    )
                }
            }
            if (photoUrl.isNullOrBlank()) {
                fallbackIcon()
            } else {
                ProductPhotoThumbnail(
                    photoUrl = photoUrl,
                    imageSize = ImageSize.THUMB_SMALL,
                    contentDescription = productName,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(thumbShape)
                        .alpha(if (isActive) 1f else 0.55f),
                    fallback = fallbackIcon
                )
            }
        }

        if (showStatusDot) {
            OwnerHistoryStatusDot(
                color = dotColor,
                borderColor = dotBorderColor,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 2.dp, y = 2.dp)
            )
        }
    }
}

internal fun sampleReferenceOwnerProducts(): List<ProductStock> = listOf(
    ProductStock(
        productId = "p1",
        sku = "SMN-50",
        productName = "Semen Gresik 50kg",
        categoryName = "Semen & Perekat",
        unitName = "Zak",
        quantity = BigDecimal("48"),
        minStock = BigDecimal("10"),
        priceBuy = BigDecimal("54000"),
        priceRetail = BigDecimal("63000"),
        priceContractor = BigDecimal("60000"),
        discount = BigDecimal.ZERO,
        isActive = true
    ),
    ProductStock(
        productId = "p2",
        sku = "BSI-10",
        productName = "Besi Beton Ulir 10mm",
        categoryName = "Besi & Baja",
        unitName = "Btg",
        quantity = BigDecimal("4"),
        minStock = BigDecimal("15"),
        priceBuy = BigDecimal("72000"),
        priceRetail = BigDecimal("85000"),
        priceContractor = BigDecimal("81000"),
        discount = BigDecimal.ZERO,
        isActive = true
    ),
    ProductStock(
        productId = "p3",
        sku = "CAT-05",
        productName = "Cat Tembok Dulux 5kg",
        categoryName = "Cat & Pelapis",
        unitName = "Galon",
        quantity = BigDecimal("18"),
        minStock = BigDecimal("5"),
        priceBuy = BigDecimal("135000"),
        priceRetail = BigDecimal("160000"),
        priceContractor = BigDecimal("152000"),
        discount = BigDecimal.ZERO,
        isActive = true
    ),
    ProductStock(
        productId = "p4",
        sku = "PIP-03",
        productName = "Pipa PVC Wavin 3 Inch",
        categoryName = "Pipa & Sanitasi",
        unitName = "Btg",
        quantity = BigDecimal("2"),
        minStock = BigDecimal("12"),
        priceBuy = BigDecimal("68000"),
        priceRetail = BigDecimal("82000"),
        priceContractor = BigDecimal("78000"),
        discount = BigDecimal.ZERO,
        isActive = true
    ),
    ProductStock(
        productId = "p5",
        sku = "KRM-40",
        productName = "Keramik Lantai 40x40 Putih",
        categoryName = "Keramik & Granit",
        unitName = "Dus",
        quantity = BigDecimal("35"),
        minStock = BigDecimal("10"),
        priceBuy = BigDecimal("48000"),
        priceRetail = BigDecimal("58000"),
        priceContractor = BigDecimal("55000"),
        discount = BigDecimal.ZERO,
        isActive = true
    ),
    ProductStock(
        productId = "p6",
        sku = "TRP-09",
        productName = "Triplek Meranti 9mm",
        categoryName = "Kayu & Triplex",
        unitName = "Lbr",
        quantity = BigDecimal("0"),
        minStock = BigDecimal("5"),
        priceBuy = BigDecimal("92000"),
        priceRetail = BigDecimal("110000"),
        priceContractor = BigDecimal("105000"),
        discount = BigDecimal.ZERO,
        isActive = false
    )
)
