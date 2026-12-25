package id.dagara.app.ui.checkout.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.checkout.CartItem
import id.dagara.app.ui.checkout.HeldCart
import id.dagara.app.ui.checkout.productKindCount
import id.dagara.app.ui.components.AppModalPrimaryButton
import id.dagara.app.ui.components.AppSheetFooter
import id.dagara.app.ui.components.AppSheetModal
import id.dagara.app.ui.dashboard.owner.OWNER_FILTER_MAX_PHONE_HEIGHT_FRACTION
import id.dagara.app.ui.dashboard.owner.ownerTextStyle
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.BrandTint
import id.dagara.app.ui.theme.ChipBg
import id.dagara.app.ui.theme.FieldErrorColor
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.LocalDagaraColors
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OwnerAmberBg
import id.dagara.app.ui.theme.OwnerAmberInk
import id.dagara.app.ui.theme.OwnerBorder
import id.dagara.app.ui.theme.OwnerPageBg
import id.dagara.app.ui.theme.SurfaceWhite
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun formatRupiah(amount: java.math.BigDecimal): String {
    val formatter = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("id-ID"))
    formatter.maximumFractionDigits = 0
    return formatter.format(amount).replace(" ", "")
}

private fun formatTime(timestamp: Long): String {
    val sdf = SimpleDateFormat("HH:mm", Locale.forLanguageTag("id-ID"))
    return sdf.format(Date(timestamp))
}

/**
 * Bottom Sheet Tunda / Parkir Pesanan bergaya Owner konsisten.
 */
@Composable
fun HoldCartDialog(
    itemCount: Int,
    defaultNote: String,
    onDismiss: () -> Unit,
    onConfirm: (note: String) -> Unit
) {
    var noteInput by remember(defaultNote) { mutableStateOf(defaultNote) }
    var validationError by remember { mutableStateOf<String?>(null) }

    AppSheetModal(
        title = "Tunda / parkir pesanan",
        subtitle = "Simpan keranjang sementara ($itemCount barang dalam antrean)",
        onDismiss = onDismiss,
        maxPhoneHeightFraction = OWNER_FILTER_MAX_PHONE_HEIGHT_FRACTION,
        footer = { isTablet ->
            AppSheetFooter(
                isTablet = isTablet,
                primaryText = "Simpan & parkir",
                onPrimaryClick = {
                    val trimmed = noteInput.trim().ifBlank { "Pesanan Parkir" }
                    onConfirm(trimmed)
                },
                secondaryText = "Batal",
                onSecondaryClick = onDismiss
            )
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = ChipBg,
                border = BorderStroke(1.dp, OwnerBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(OwnerAmberBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Outlined.BookmarkAdd,
                            contentDescription = null,
                            tint = OwnerAmberInk,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Pesanan disimpan sementara",
                            style = ownerTextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                        )
                        Text(
                            text = "Keranjang saat ini akan disimpan agar kasir dapat melayani pelanggan lain. Panggil kembali lewat tombol Parkir.",
                            style = ownerTextStyle(fontSize = 12.sp, lineHeight = 17.sp, color = Muted)
                        )
                    }
                }
            }

            if (!validationError.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(FieldErrorColor.copy(alpha = 0.08f))
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = validationError!!,
                        style = ownerTextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, color = FieldErrorColor)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Label / catatan pesanan *",
                    style = ownerTextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                )

                OutlinedTextField(
                    value = noteInput,
                    onValueChange = {
                        noteInput = it
                        validationError = null
                    },
                    placeholder = {
                        Text("Contoh: Bpk. Bambang (Semen)", style = ownerTextStyle(fontSize = 13.sp, lineHeight = 18.sp, color = Muted))
                    },
                    trailingIcon = {
                        if (noteInput.isNotBlank()) {
                            IconButton(onClick = { noteInput = ""; validationError = null }) {
                                Icon(
                                    Icons.Outlined.Cancel,
                                    contentDescription = "Hapus input",
                                    tint = Muted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Brand,
                        unfocusedBorderColor = OwnerBorder,
                        focusedContainerColor = SurfaceWhite,
                        unfocusedContainerColor = ChipBg
                    ),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = {
                        val trimmed = noteInput.trim().ifBlank { "Pesanan Parkir" }
                        onConfirm(trimmed)
                    })
                )
            }

            val presets = listOf("Pesanan Pelanggan", "Tunggu Pembayaran", "Ambil Barang", "Proyek Baru")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                presets.forEach { preset ->
                    val isSelected = noteInput == preset
                    Surface(
                        onClick = {
                            noteInput = preset
                            validationError = null
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) BrandTint else SurfaceWhite,
                        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, if (isSelected) Brand else OwnerBorder),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = preset,
                                style = ownerTextStyle(
                                    fontSize = 10.5.sp,
                                    lineHeight = 14.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (isSelected) Brand else Ink
                                ),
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

/**
 * Bottom sheet daftar pesanan terparkir untuk dipulihkan (resume) atau dihapus.
 */
@Composable
fun HeldCartsSheet(
    heldCarts: List<HeldCart>,
    onDismiss: () -> Unit,
    onResumeCart: (heldCartId: String) -> Unit,
    onDeleteCart: (heldCartId: String) -> Unit,
    uncertainOrderIds: Set<String> = emptySet(),
    checkingOrderId: String? = null,
    onRecheck: (heldCartId: String) -> Unit = {},
) {
    AppSheetModal(
        title = "Pesanan terparkir",
        subtitle = "${heldCarts.size} transaksi tertunda",
        onDismiss = onDismiss,
        maxPhoneHeightFraction = 0.78f,
        scrollable = false,
        footer = { isTablet ->
            AppSheetFooter(
                isTablet = isTablet,
                primaryText = "Tutup",
                onPrimaryClick = onDismiss
            )
        }
    ) { isTablet ->
        val horizontalPadding = if (isTablet) 24.dp else 20.dp
        if (heldCarts.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 36.dp, horizontal = horizontalPadding),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Outlined.ShoppingCart,
                        contentDescription = null,
                        tint = Muted.copy(alpha = 0.5f),
                        modifier = Modifier.size(36.dp)
                    )
                    Text(
                        text = "Tidak ada pesanan yang sedang diparkir.",
                        style = ownerTextStyle(fontSize = 14.sp, lineHeight = 20.sp, color = Muted)
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .padding(horizontal = horizontalPadding),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp)
            ) {
                items(heldCarts, key = { it.id }) { held ->
                    HeldCartCard(
                        heldCart = held,
                        onResume = { onResumeCart(held.id) },
                        onDelete = { onDeleteCart(held.id) },
                        isUncertain = held.id in uncertainOrderIds,
                        isChecking = held.id == checkingOrderId,
                        canRecheck = checkingOrderId == null,
                        onRecheck = { onRecheck(held.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun HeldCartCard(
    heldCart: HeldCart,
    onResume: () -> Unit,
    onDelete: () -> Unit,
    isUncertain: Boolean = false,
    isChecking: Boolean = false,
    canRecheck: Boolean = true,
    onRecheck: () -> Unit = {},
) {

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = OwnerPageBg),
        border = BorderStroke(1.dp, OwnerBorder)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Text(
                        text = heldCart.note,
                        style = ownerTextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, color = Ink),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = ChipBg
                    ) {
                        Text(
                            text = formatTime(heldCart.createdAt),
                            style = ownerTextStyle(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold, color = Muted, tabularNumbers = true),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                if (!isUncertain) {
                    IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                        Icon(
                            Icons.Outlined.DeleteOutline,
                            contentDescription = "Hapus",
                            tint = FieldErrorColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${heldCart.items.productKindCount()} barang",
                    style = ownerTextStyle(fontSize = 13.sp, lineHeight = 18.sp, color = Muted)
                )
                Text(
                    text = formatRupiah(heldCart.finalTotal),
                    style = ownerTextStyle(fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, color = Brand, tabularNumbers = true)
                )
            }

            if (heldCart.customer != null || heldCart.isDeliveryEnabled) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (heldCart.customer != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.PersonOutline, null, tint = Muted, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = heldCart.customer.name,
                                style = ownerTextStyle(fontSize = 11.5.sp, lineHeight = 16.sp, color = Muted)
                            )
                        }
                    }
                    if (heldCart.isDeliveryEnabled) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.LocalShipping, null, tint = Brand, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Kirim",
                                style = ownerTextStyle(fontSize = 11.5.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, color = Brand)
                            )
                        }
                    }
                }
            }

            if (isUncertain) UncertainOrderNote()
            AppModalPrimaryButton(
                text = when {
                    isChecking -> "Memeriksa…"
                    isUncertain -> "Periksa lagi"
                    else -> "Muat ke keranjang"
                },
                onClick = if (isUncertain) onRecheck else onResume,
                enabled = !isUncertain || canRecheck,
                height = if (isUncertain) 48.dp else 46.dp,
                cornerRadius = 12.dp,
                fontSize = 14.sp,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun UncertainOrderNote() {
    val colors = LocalDagaraColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(colors.latarKuning)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = "Belum pasti tersimpan",
            style = ownerTextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, color = colors.teksPeringatan),
        )
        Text(
            text = "Jangan jual ulang barangnya. Sambungkan internet, lalu tekan Periksa lagi. Kiriman yang sama tidak tercatat dua kali.",
            style = ownerTextStyle(fontSize = 12.sp, lineHeight = 17.sp, color = colors.teksPeringatan),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun HeldCartCardUncertainPreview() {
    HeldCartCard(
        heldCart = HeldCart(
            id = "a",
            note = "Pesanan Bu Sari",
            items = listOf(CartItem("p", "Semen", java.math.BigDecimal("70000"), java.math.BigDecimal(2))),
            subtotal = java.math.BigDecimal("140000"),
            finalTotal = java.math.BigDecimal("140000"),
        ),
        onResume = {},
        onDelete = {},
        isUncertain = true,
    )
}
