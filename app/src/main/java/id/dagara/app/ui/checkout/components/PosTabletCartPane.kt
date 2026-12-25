package id.dagara.app.ui.checkout.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.dagara.app.ui.checkout.CartItem
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.toQuantityText
import id.dagara.app.ui.common.toRupiahText
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.BrandTint
import id.dagara.app.ui.theme.ChipBg
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.OwnerGreenInk
import id.dagara.app.ui.theme.OwnerIconTintSoft
import id.dagara.app.ui.theme.OwnerLine
import id.dagara.app.ui.theme.OwnerPageBg
import id.dagara.app.ui.theme.OwnerTextMuted
import id.dagara.app.ui.theme.OwnerTextPrimary
import id.dagara.app.ui.theme.SurfaceWhite
import java.math.BigDecimal

/**
 * Panel pesanan langsung untuk tampilan POS kasir di tablet (>= 720dp),
 * penuh tinggi tanpa border dengan gaya Owner yang bersih.
 */
@Composable
fun PosTabletCartPane(
    state: CheckoutUiState,
    cartItemCount: Int,
    cartSubtotal: BigDecimal,
    onUpdateQty: (String, BigDecimal) -> Unit,
    onToggleUnit: (String, Boolean) -> Unit,
    onClearCustomer: () -> Unit,
    onOpenCustomerPicker: () -> Unit = {},
    onOpenHoldCartDialog: () -> Unit,
    onNavigateToPayment: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RectangleShape,
) {
    Surface(
        modifier = modifier
            .fillMaxHeight()
            .testTag("pos-tablet-cart-pane"),
        shape = shape,
        color = SurfaceWhite,
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Pesanan",
                        style = PosTypography.section(OwnerTextPrimary)
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (cartItemCount > 0) BrandTint else ChipBg,
                        shadowElevation = 0.dp
                    ) {
                        Text(
                            text = "$cartItemCount item",
                            style = PosTypography.caption(
                                color = if (cartItemCount > 0) OwnerGreenInk else OwnerTextMuted,
                                fontWeight = FontWeight.SemiBold
                            ),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                if (state.heldCarts.isNotEmpty()) {
                    Text(
                        text = "${state.heldCarts.size} parkir",
                        style = PosTypography.caption(OwnerGreenInk, FontWeight.Medium)
                    )
                }
            }

            // Customer badge strip
            val selectedCustomer = state.selectedCustomer
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 16.dp)
                    .heightIn(min = 56.dp)
                    .testTag("pos-tablet-customer-picker"),
                onClick = onOpenCustomerPicker,
                shape = RoundedCornerShape(PosMetrics.ControlRadius),
                color = OwnerPageBg,
                shadowElevation = 0.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selectedCustomer != null) OwnerIconTintSoft else ChipBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = OwnerIcons.Customers,
                                contentDescription = null,
                                tint = if (selectedCustomer != null) OwnerGreenInk else OwnerTextMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Pelanggan",
                                style = PosTypography.caption(OwnerTextMuted)
                            )
                            Text(
                                text = selectedCustomer?.name ?: "Pelanggan Umum",
                                style = PosTypography.bodyMedium(OwnerTextPrimary),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (selectedCustomer != null) {
                        Box(
                            modifier = Modifier
                                .size(PosMetrics.MinTouchTarget)
                                .clip(CircleShape)
                                .clickable(role = Role.Button, onClick = onClearCustomer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = OwnerIcons.CloseX,
                                contentDescription = "Hapus pelanggan",
                                tint = OwnerTextMuted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier.size(36.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = OwnerIcons.ChevronRight,
                                contentDescription = "Pilih pelanggan",
                                tint = OwnerTextMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = OwnerLine, thickness = 1.dp)

            if (state.cartItems.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(BrandTint),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = OwnerIcons.Cart,
                                contentDescription = null,
                                tint = OwnerGreenInk,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Text(
                            text = "Belum ada produk",
                            style = PosTypography.section(OwnerTextPrimary),
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Ketuk produk untuk menambahkan ke pesanan.",
                            style = PosTypography.supporting(OwnerTextMuted),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp)
                ) {
                    itemsIndexed(
                        items = state.cartItems,
                        key = { _, item -> item.cartItemId }
                    ) { index, item ->
                        if (index > 0) {
                            HorizontalDivider(
                                color = OwnerLine,
                                thickness = 1.dp,
                                modifier = Modifier.padding(vertical = 12.dp)
                            )
                        }
                        PosTabletCartItemRow(
                            item = item,
                            onDecreaseQty = { onUpdateQty(item.cartItemId, item.quantity - BigDecimal.ONE) },
                            onIncreaseQty = { onUpdateQty(item.cartItemId, item.quantity + BigDecimal.ONE) },
                            onToggleUnit = {
                                onToggleUnit(item.cartItemId, !item.isSecondaryUnit)
                            }
                        )
                    }
                }

                // Summary & Primary CTA footer (hanya tampil saat ada item)
                HorizontalDivider(color = OwnerLine, thickness = 1.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(PosMetrics.SmallGap)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Subtotal",
                            style = PosTypography.body(OwnerTextMuted)
                        )
                        Text(
                            text = cartSubtotal.toRupiahText(),
                            style = PosTypography.bodyMedium(OwnerTextPrimary)
                        )
                    }

                    if (state.totalDiscount > BigDecimal.ZERO) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Diskon",
                                style = PosTypography.body(OwnerTextMuted)
                            )
                            Text(
                                text = "-${state.totalDiscount.toRupiahText()}",
                                style = PosTypography.bodyMedium(OwnerGreenInk)
                            )
                        }
                    }

                    if (state.taxEnabled && state.taxAmount > BigDecimal.ZERO) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = state.taxLabel,
                                style = PosTypography.body(OwnerTextMuted)
                            )
                            Text(
                                text = state.taxAmount.toRupiahText(),
                                style = PosTypography.bodyMedium(OwnerTextPrimary)
                            )
                        }
                    }

                    val displayTotal = if (state.finalTotal > BigDecimal.ZERO || cartSubtotal == BigDecimal.ZERO) {
                        state.finalTotal
                    } else {
                        cartSubtotal
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Total",
                            style = PosTypography.section(OwnerTextPrimary)
                        )
                        Text(
                            text = displayTotal.toRupiahText(),
                            style = PosTypography.total(OwnerTextPrimary)
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(PosMetrics.ItemGap)
                    ) {
                        Button(
                            onClick = onOpenHoldCartDialog,
                            shape = RoundedCornerShape(PosMetrics.ControlRadius),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = BrandTint,
                                contentColor = OwnerGreenInk
                            ),
                            elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                            modifier = Modifier.height(PosMetrics.PrimaryButtonHeight)
                        ) {
                            Text(
                                text = "Tahan",
                                style = PosTypography.bodyMedium(OwnerGreenInk),
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        Button(
                            onClick = onNavigateToPayment,
                            shape = RoundedCornerShape(PosMetrics.ControlRadius),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Brand,
                                contentColor = OnBrand
                            ),
                            elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(PosMetrics.PrimaryButtonHeight)
                                .testTag("pos-tablet-pay-button")
                        ) {
                            Text(
                                text = "Bayar ${displayTotal.toRupiahText()}",
                                style = PosTypography.bodyMedium(OnBrand),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PosTabletCartItemRow(
    item: CartItem,
    onDecreaseQty: () -> Unit,
    onIncreaseQty: () -> Unit,
    onToggleUnit: () -> Unit,
) {
    val lineTotal = item.unitPrice.multiply(item.quantity)
    val unitLabel = item.unitName.ifBlank { "pcs" }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Text(
                text = item.productName,
                style = PosTypography.bodyMedium(OwnerTextPrimary),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            )

            if (item.hasSecondaryUnit) {
                Box(
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .clickable(role = Role.Button, onClick = onToggleUnit),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (item.isSecondaryUnit) BrandTint else ChipBg,
                        shadowElevation = 0.dp
                    ) {
                        Text(
                            text = unitLabel,
                            style = PosTypography.caption(
                                color = if (item.isSecondaryUnit) OwnerGreenInk else OwnerTextMuted,
                                fontWeight = FontWeight.SemiBold
                            ),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        Text(
            text = "${item.unitPrice.toRupiahText()} / $unitLabel",
            style = PosTypography.supporting(OwnerTextMuted)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = onDecreaseQty),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(ChipBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = OwnerIcons.Minus,
                            contentDescription = "Kurangi kuantitas",
                            tint = OwnerTextPrimary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }

                Text(
                    text = item.quantity.toQuantityText(),
                    style = PosTypography.bodyMedium(OwnerTextPrimary),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(min = 24.dp)
                )

                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = onIncreaseQty),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(BrandTint),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = OwnerIcons.Plus,
                            contentDescription = "Tambah kuantitas",
                            tint = OwnerGreenInk,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }

            Text(
                text = lineTotal.toRupiahText(),
                style = PosTypography.price(OwnerTextPrimary)
            )
        }
    }
}
