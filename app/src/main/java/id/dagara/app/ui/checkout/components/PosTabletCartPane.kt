package id.dagara.app.ui.checkout.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import id.dagara.app.ui.theme.PlusJakartaSans
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.dagara.app.ui.checkout.CartItem
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.toQuantityText
import id.dagara.app.ui.common.toRupiahText
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import java.math.BigDecimal
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import id.dagara.app.ui.checkout.productKindCount
import id.dagara.app.ui.kasir.jual.KasirJualActions
import id.dagara.app.ui.kasir.jual.KasirPayBar
import id.dagara.app.ui.kasir.jual.KasirPayButton
import id.dagara.app.ui.kasir.jual.KasirShiftNeeded
import id.dagara.app.ui.kasir.jual.PayBarNote
import id.dagara.app.ui.theme.rememberDagaraColors

/**
 * Panel pesanan langsung untuk tampilan POS kasir di tablet (>= 720dp),
 * penuh tinggi tanpa border dengan gaya Owner yang bersih.
 */
@Composable
internal fun PosTabletCartPane(
    state: CheckoutUiState,
    payBar: KasirPayBar,
    actions: KasirJualActions,
    modifier: Modifier = Modifier,
    shape: Shape = RectangleShape,
) {
    val colors = rememberDagaraColors()
    val cartItemCount = state.cartItems.productKindCount()
    // Tanpa shift aktif isi keranjang tidak boleh berubah.
    val canEdit = state.hasActiveCashSession
    Surface(
        modifier = modifier
            .fillMaxHeight()
            .testTag("pos-tablet-cart-pane"),
        shape = shape,
        color = colors.permukaan,
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier.fillMaxSize().statusBarsPadding()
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
                        style = PaneTypography.section(colors.teks)
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (cartItemCount > 0) colors.latarHijau else colors.hover,
                        shadowElevation = 0.dp
                    ) {
                        Text(
                            text = "$cartItemCount barang",
                            style = PaneTypography.caption(
                                color = if (cartItemCount > 0) colors.hijau else colors.teksKedua,
                                fontWeight = FontWeight.SemiBold
                            ),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                if (state.heldCarts.isNotEmpty()) {
                    Text(
                        text = "${state.heldCarts.size} diparkir",
                        style = PaneTypography.caption(colors.hijau, FontWeight.Medium)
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
                onClick = { if (canEdit) actions.onPickCustomer() },
                shape = RoundedCornerShape(PosMetrics.ControlRadius),
                color = colors.latar,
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
                                .background(if (selectedCustomer != null) colors.latarHijau else colors.hover),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = OwnerIcons.Customers,
                                contentDescription = null,
                                tint = if (selectedCustomer != null) colors.hijau else colors.teksKedua,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Pelanggan",
                                style = PaneTypography.caption(colors.teksKedua)
                            )
                            Text(
                                text = selectedCustomer?.name ?: "Pelanggan umum",
                                style = PaneTypography.bodyMedium(colors.teks),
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
                                .clickable(role = Role.Button, onClick = { if (canEdit) actions.onClearCustomer() }),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = OwnerIcons.CloseX,
                                contentDescription = "Hapus pelanggan",
                                tint = colors.teksKedua,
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
                                tint = colors.teksKedua,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = colors.garis, thickness = 1.dp)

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
                                .background(colors.latarHijau),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = OwnerIcons.Cart,
                                contentDescription = null,
                                tint = colors.hijau,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Text(
                            text = "Belum ada produk",
                            style = PaneTypography.section(colors.teks),
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Ketuk produk untuk menambahkan ke pesanan.",
                            style = PaneTypography.supporting(colors.teksKedua),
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
                                color = colors.garis,
                                thickness = 1.dp,
                                modifier = Modifier.padding(vertical = 12.dp)
                            )
                        }
                        PosTabletCartItemRow(
                            item = item,
                            onDecreaseQty = { if (canEdit) actions.onUpdateQty(item.cartItemId, item.quantity - BigDecimal.ONE) },
                            onIncreaseQty = { if (canEdit) actions.onUpdateQty(item.cartItemId, item.quantity + BigDecimal.ONE) },
                            onToggleUnit = {
                                if (canEdit) actions.onToggleUnit(item.cartItemId, !item.isSecondaryUnit)
                            }
                        )
                    }
                }

                // Ringkasan dan tombol (hanya tampil saat ada barang)
                HorizontalDivider(color = colors.garis, thickness = 1.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (payBar is KasirPayBar.Pay) Modifier.navigationBarsPadding() else Modifier)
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
                            style = PaneTypography.body(colors.teksKedua)
                        )
                        Text(
                            text = state.subtotal.toRupiahText(),
                            style = PaneTypography.bodyMedium(colors.teks)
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
                                style = PaneTypography.body(colors.teksKedua)
                            )
                            Text(
                                text = "-${state.totalDiscount.toRupiahText()}",
                                style = PaneTypography.bodyMedium(colors.hijau)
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
                                style = PaneTypography.body(colors.teksKedua)
                            )
                            Text(
                                text = state.taxAmount.toRupiahText(),
                                style = PaneTypography.bodyMedium(colors.teks)
                            )
                        }
                    }

                    if (state.roundingAmount.signum() != 0) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = "Pembulatan", style = PaneTypography.body(colors.teksKedua))
                            Text(
                                text = (if (state.roundingAmount.signum() > 0) "+" else "-") + state.roundingAmount.abs().toRupiahText(),
                                style = PaneTypography.bodyMedium(colors.teks)
                            )
                        }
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
                            style = PaneTypography.section(colors.teks)
                        )
                        Text(
                            text = state.finalTotal.toRupiahText(),
                            style = PaneTypography.total(colors.teks)
                        )
                    }

                    if (payBar is KasirPayBar.Pay) {
                        PayBarNote(payBar, colors)
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(PosMetrics.ItemGap)
                        ) {
                            Button(
                                onClick = actions.onHoldCart,
                                enabled = canEdit && !payBar.isUncertain,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.latarHijau,
                                    contentColor = colors.hijau,
                                    disabledContainerColor = colors.garis,
                                    disabledContentColor = colors.teksKedua,
                                ),
                                elevation = null,
                                modifier = Modifier.heightIn(min = 52.dp).testTag("kasir-pane-hold")
                            ) {
                                Text(text = "Tahan", style = PaneTypography.bodyMedium(Color.Unspecified), maxLines = 1, softWrap = false)
                            }
                            KasirPayButton(payBar, actions, colors, label = "Bayar", modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
            if (payBar is KasirPayBar.NeedShift) {
                HorizontalDivider(color = colors.garis, thickness = 1.dp)
                Column(modifier = Modifier.navigationBarsPadding().padding(20.dp)) {
                    KasirShiftNeeded(payBar, actions.onOpenShift, colors)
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
    val colors = rememberDagaraColors()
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
                style = PaneTypography.bodyMedium(colors.teks),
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
                        color = if (item.isSecondaryUnit) colors.latarHijau else colors.hover,
                        shadowElevation = 0.dp
                    ) {
                        Text(
                            text = unitLabel,
                            style = PaneTypography.caption(
                                color = if (item.isSecondaryUnit) colors.hijau else colors.teksKedua,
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
            style = PaneTypography.supporting(colors.teksKedua)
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
                            .background(colors.hover),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = OwnerIcons.Minus,
                            contentDescription = "Kurangi kuantitas",
                            tint = colors.teks,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }

                Text(
                    text = item.quantity.toQuantityText(),
                    style = PaneTypography.bodyMedium(colors.teks),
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
                            .background(colors.latarHijau),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = OwnerIcons.Plus,
                            contentDescription = "Tambah kuantitas",
                            tint = colors.hijau,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }

            Text(
                text = lineTotal.toRupiahText(),
                style = PaneTypography.price(colors.teks)
            )
        }
    }
}

/** Gaya teks panel dalam Plus Jakarta Sans. */
private object PaneTypography {
    fun section(color: Color) = PosTypography.section(color).dagara()
    fun body(color: Color) = PosTypography.body(color).dagara()
    fun bodyMedium(color: Color) = PosTypography.bodyMedium(color).dagara()
    fun supporting(color: Color) = PosTypography.supporting(color).dagara()
    fun price(color: Color) = PosTypography.price(color).dagara()
    fun total(color: Color) = PosTypography.total(color).dagara()
    fun caption(color: Color, fontWeight: FontWeight = FontWeight.Medium) = PosTypography.caption(color, fontWeight).dagara()

    private fun TextStyle.dagara() = copy(fontFamily = PlusJakartaSans)
}
