package id.dagara.app.ui.checkout.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.PauseCircleOutline
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material.icons.outlined.SyncAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.DiscountType
import id.dagara.app.ui.checkout.CartItem
import id.dagara.app.ui.checkout.PaymentMethod
import id.dagara.app.ui.checkout.estimateDiscountAmount
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.dashboard.owner.ownerTextStyle
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.BrandTint
import id.dagara.app.ui.theme.ChipBg
import id.dagara.app.ui.theme.FieldErrorColor
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.OwnerAmberBg
import id.dagara.app.ui.theme.OwnerAmberInk
import id.dagara.app.ui.theme.OwnerCardBorder
import id.dagara.app.ui.theme.OwnerGreenInk
import id.dagara.app.ui.theme.OwnerPageBg
import id.dagara.app.ui.theme.OwnerTextMuted
import id.dagara.app.ui.theme.OwnerTextPrimary
import id.dagara.app.ui.theme.SurfaceWhite
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale

private val CartQtyIncreaseBg = Color(0xFFD7EDE0)
private val CartTagBorderAmber = Color(0xFFEBD39E)
private val CartTagBorderGreen = Color(0xFF93C5AC)

@Composable
fun CartItemCard(
    item: CartItem,
    sku: String,
    unitName: String,
    onIncrease: () -> Unit,
    onDecrease: () -> Unit,
    onRemove: () -> Unit,
    onDiscountClick: () -> Unit,
    onToggleUnit: ((Boolean) -> Unit)? = null,
    onRemoveDiscount: (() -> Unit)? = null,
    onNoteClick: (() -> Unit)? = null,
    isReceiptMode: Boolean = false,
) {
    val lineGross = item.unitPrice.multiply(item.quantity.toBigDecimal())
    val discountAmount = estimateDiscountAmount(lineGross, item.discountRequest)
    val hasDiscount = item.discountRequest != null && discountAmount > BigDecimal.ZERO
    val lineNet = lineGross.subtract(discountAmount).coerceAtLeast(BigDecimal.ZERO)
    val effectiveUnit = unitName.ifBlank { "pcs" }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = if (isReceiptMode) RectangleShape else RoundedCornerShape(PosMetrics.CardRadius),
        color = if (isReceiptMode) Color.Transparent else SurfaceWhite,
        border = if (isReceiptMode) null else BorderStroke(1.dp, OwnerCardBorder),
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = 16.dp,
                    vertical = if (isReceiptMode) 14.dp else 14.dp
                ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Baris 1: Nama produk + harga satuan/SKU (kiri) dan subtotal baris (kanan)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = item.productName,
                        style = PosTypography.itemTitle(OwnerTextPrimary),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    val unitAndSku = buildString {
                        append(formatRupiah(item.unitPrice))
                        append(" / $effectiveUnit")
                        if (sku.isNotBlank()) {
                            append(" · $sku")
                        }
                    }
                    Text(
                        text = unitAndSku,
                        style = PosTypography.supporting(OwnerTextMuted),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (item.isContractorPriceApplied) {
                        CartInlineTag(
                            text = "Harga Kontraktor",
                            bg = Color(0xFFE6F0FA),
                            border = Color(0xFFBFDBFE),
                            textColor = Color(0xFF1D4ED8),
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    } else {
                        val minTierQty = item.appliedPriceTierMinQty
                        if (minTierQty != null) {
                            val minQtyText = minTierQty.stripTrailingZeros().toPlainString()
                            val tierUnitLabel = item.baseUnitName.ifBlank { effectiveUnit }.trim()
                            val suffix = if (tierUnitLabel.isNotBlank()) " $tierUnitLabel" else ""
                            CartInlineTag(
                                text = "Grosir >= $minQtyText$suffix",
                                bg = CartQtyIncreaseBg,
                                border = CartTagBorderGreen,
                                textColor = OwnerGreenInk,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                    }

                    val request = item.discountRequest
                    if (request != null) {
                        val discountLabel = when (request.type) {
                            DiscountType.PERCENTAGE -> "Diskon ${request.value.stripTrailingZeros().toPlainString()}%"
                            DiscountType.FIXED_AMOUNT -> {
                                val prefix = if (item.isMasterDiscountApplied) "Promo" else "Diskon"
                                "$prefix ${formatRupiah(request.value)}"
                            }
                        }
                        Surface(
                            onClick = onDiscountClick,
                            shape = RoundedCornerShape(8.dp),
                            color = OwnerAmberBg,
                            border = BorderStroke(1.dp, CartTagBorderAmber),
                            modifier = Modifier.padding(top = 2.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.LocalOffer,
                                    contentDescription = null,
                                    tint = OwnerAmberInk,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = discountLabel,
                                    style = PosTypography.caption(OwnerAmberInk, FontWeight.SemiBold)
                                )
                                if (onRemoveDiscount != null) {
                                    Box(
                                        modifier = Modifier
                                            .size(18.dp)
                                            .clip(CircleShape)
                                            .clickable(role = Role.Button, onClick = onRemoveDiscount),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = "Hapus diskon",
                                            tint = OwnerAmberInk,
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (!item.note.isNullOrBlank()) {
                        Surface(
                            onClick = { onNoteClick?.invoke() },
                            enabled = onNoteClick != null,
                            shape = RoundedCornerShape(8.dp),
                            color = OwnerPageBg,
                            modifier = Modifier.padding(top = 2.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.EditNote,
                                    contentDescription = null,
                                    tint = OwnerTextMuted,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = item.note,
                                    style = PosTypography.caption(OwnerTextPrimary, FontWeight.Normal),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    if (hasDiscount) {
                        Text(
                            text = formatRupiah(lineGross),
                            style = PosTypography.caption(OwnerTextMuted, FontWeight.Normal)
                                .merge(TextStyle(textDecoration = TextDecoration.LineThrough))
                        )
                    }
                    Text(
                        text = formatRupiah(if (hasDiscount) lineNet else lineGross),
                        style = PosTypography.price(OwnerTextPrimary),
                        maxLines = 1
                    )
                }
            }

            // Baris 2: Modifier ringkas (kiri) + Stepper kuantitas bersih (kanan)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (item.hasSecondaryUnit && onToggleUnit != null) {
                        val unitLabel = if (item.isSecondaryUnit) {
                            item.secondaryUnitName ?: "Satuan 2"
                        } else {
                            item.baseUnitName.ifBlank { "Utama" }
                        }
                        CartModifierChip(
                            label = unitLabel,
                            icon = Icons.Outlined.SyncAlt,
                            isActive = item.isSecondaryUnit,
                            onClick = { onToggleUnit(!item.isSecondaryUnit) }
                        )
                    }

                    if (item.discountRequest == null) {
                        CartModifierChip(
                            label = "Diskon",
                            icon = Icons.Outlined.LocalOffer,
                            isActive = false,
                            onClick = onDiscountClick
                        )
                    }

                    if (onNoteClick != null && item.note.isNullOrBlank()) {
                        CartModifierChip(
                            label = "Catatan",
                            icon = Icons.Outlined.EditNote,
                            isActive = false,
                            onClick = onNoteClick
                        )
                    }
                }

                CartQuantityStepper(
                    quantity = item.quantity,
                    onDecrease = if (item.quantity <= 1) onRemove else onDecrease,
                    onIncrease = onIncrease,
                    isDeleteOnDecrease = item.quantity <= 1
                )
            }
        }
    }
}

@Composable
private fun CartInlineTag(
    text: String,
    bg: Color,
    border: Color,
    textColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = bg,
        border = BorderStroke(1.dp, border),
        modifier = modifier
    ) {
        Text(
            text = text,
            style = PosTypography.caption(textColor, FontWeight.SemiBold),
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun CartModifierChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isActive: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = if (isActive) BrandTint else OwnerPageBg,
        border = if (isActive) BorderStroke(1.dp, CartTagBorderGreen) else null,
        modifier = Modifier.heightIn(min = 32.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isActive) OwnerGreenInk else OwnerTextMuted,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = PosTypography.caption(
                    color = if (isActive) OwnerGreenInk else OwnerTextMuted,
                    fontWeight = FontWeight.Medium
                )
            )
        }
    }
}

@Composable
private fun CartQuantityStepper(
    quantity: Int,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    isDeleteOnDecrease: Boolean,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Box(
            modifier = Modifier
                .size(width = 40.dp, height = 44.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onDecrease),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(if (isDeleteOnDecrease) Color(0xFFFEE2E2) else ChipBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isDeleteOnDecrease) OwnerIcons.Trash else OwnerIcons.Minus,
                    contentDescription = if (isDeleteOnDecrease) "Hapus Item" else "Kurang Qty",
                    tint = if (isDeleteOnDecrease) FieldErrorColor else OwnerTextPrimary,
                    modifier = Modifier.size(15.dp)
                )
            }
        }

        Text(
            text = quantity.toString(),
            style = PosTypography.bodyMedium(OwnerTextPrimary).copy(fontWeight = FontWeight.SemiBold),
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(min = 24.dp)
        )

        Box(
            modifier = Modifier
                .size(width = 40.dp, height = 44.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onIncrease),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(CartQtyIncreaseBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = OwnerIcons.Plus,
                    contentDescription = "Tambah Qty",
                    tint = OwnerGreenInk,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

@Composable
fun CartCalculationRow(
    label: String,
    value: String,
    isDiscount: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = PosTypography.supporting(OwnerTextMuted)
        )
        Text(
            text = value,
            style = PosTypography.bodyMedium(
                color = if (isDiscount) OwnerAmberInk else OwnerTextPrimary
            )
        )
    }
}

@Composable
fun PaymentMethodSelector(
    selectedMethod: PaymentMethod,
    onSelectPayment: (PaymentMethod) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Metode pembayaran",
                style = PosTypography.caption(OwnerTextMuted, FontWeight.SemiBold)
            )
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = CartQtyIncreaseBg
            ) {
                Text(
                    text = selectedMethod.displayName(),
                    style = PosTypography.caption(OwnerGreenInk, FontWeight.SemiBold),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            listOf(PaymentMethod.TUNAI, PaymentMethod.QRIS, PaymentMethod.TRANSFER).forEach { method ->
                val isSelected = method == selectedMethod
                PaymentMethodOptionTile(
                    label = method.displayName(),
                    icon = when (method) {
                        PaymentMethod.TUNAI -> Icons.Outlined.Payments
                        PaymentMethod.QRIS -> Icons.Outlined.QrCode2
                        PaymentMethod.TRANSFER -> Icons.Outlined.AccountBalance
                        else -> Icons.Outlined.Payments
                    },
                    isSelected = isSelected,
                    onClick = { onSelectPayment(method) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            listOf(PaymentMethod.HUTANG, PaymentMethod.DP).forEach { method ->
                val isSelected = method == selectedMethod
                val label = if (method == PaymentMethod.HUTANG) "Hutang / Tempo" else "DP Proyek"
                PaymentMethodOptionTile(
                    label = label,
                    icon = when (method) {
                        PaymentMethod.HUTANG -> Icons.Outlined.Receipt
                        PaymentMethod.DP -> Icons.Outlined.AccountBalanceWallet
                        else -> Icons.Outlined.Receipt
                    },
                    isSelected = isSelected,
                    onClick = { onSelectPayment(method) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun PaymentMethodOptionTile(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(PosMetrics.ControlRadius),
        color = if (isSelected) Brand else SurfaceWhite,
        border = BorderStroke(
            width = 1.dp,
            color = if (isSelected) Brand else OwnerCardBorder
        ),
        shadowElevation = 0.dp,
        modifier = modifier.height(44.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (isSelected) OnBrand else OwnerTextMuted,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = PosTypography.caption(
                    color = if (isSelected) OnBrand else OwnerTextPrimary,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun CartEmptyState(
    onBackToPos: () -> Unit,
    modifier: Modifier = Modifier,
    heldCartsCount: Int = 0,
    onOpenHeldCarts: (() -> Unit)? = null,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .background(OwnerPageBg)
            .padding(24.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .background(BrandTint, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = OwnerIcons.Cart,
                    contentDescription = null,
                    tint = OwnerGreenInk,
                    modifier = Modifier.size(32.dp)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "Keranjang masih kosong",
                style = ownerTextStyle(20.sp, 26.sp, FontWeight.Bold, OwnerTextPrimary)
            )

            Text(
                text = "Pilih produk dari katalog POS untuk memulai transaksi.",
                style = PosTypography.supporting(OwnerTextMuted),
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 300.dp)
            )

            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = onBackToPos,
                shape = RoundedCornerShape(PosMetrics.ControlRadius),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Brand,
                    contentColor = OnBrand
                ),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                contentPadding = PaddingValues(horizontal = 24.dp),
                modifier = Modifier.height(PosMetrics.MinTouchTarget)
            ) {
                Icon(
                    imageVector = OwnerIcons.Plus,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Pilih Produk",
                    style = PosTypography.bodyMedium(OnBrand)
                )
            }

            if (heldCartsCount > 0 && onOpenHeldCarts != null) {
                OutlinedButton(
                    onClick = onOpenHeldCarts,
                    shape = RoundedCornerShape(PosMetrics.ControlRadius),
                    border = BorderStroke(1.dp, OwnerCardBorder),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = SurfaceWhite,
                        contentColor = OwnerTextPrimary
                    ),
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    modifier = Modifier.height(PosMetrics.MinTouchTarget)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PauseCircleOutline,
                        contentDescription = null,
                        tint = OwnerAmberInk,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Buka parkir ($heldCartsCount)",
                        style = PosTypography.bodyMedium(OwnerTextPrimary)
                    )
                }
            }
        }
    }
}

private fun formatRupiah(amount: BigDecimal): String {
    val formatter = NumberFormat.getNumberInstance(Locale.forLanguageTag("id-ID"))
    return "Rp ${formatter.format(amount)}"
}

