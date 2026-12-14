package id.dagara.app.ui.payables

import id.dagara.app.ui.common.parseWholeRupiahOrExactRemainingInput

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.SupplierPayable
import id.dagara.app.ui.components.AppSheetFooter
import id.dagara.app.ui.components.AppSheetModal
import id.dagara.app.ui.dashboard.owner.ownerTextStyle
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.BrandTint
import id.dagara.app.ui.theme.ChipBg
import id.dagara.app.ui.theme.FieldErrorColor
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OwnerAmberInk
import id.dagara.app.ui.theme.OwnerBorder
import id.dagara.app.ui.theme.SurfaceWhite
import java.math.BigDecimal

@Composable
internal fun SupplierPaymentDialog(
    payable: SupplierPayable,
    uiState: SupplierDebtUiState,
    onAmountChanged: (String) -> Unit,
    onMethodChanged: (SupplierPaymentMethod) -> Unit,
    onReferenceChanged: (String) -> Unit,
    onNotesChanged: (String) -> Unit,
    onDismiss: () -> Unit,
    onSubmit: () -> Unit
) {
    val isAmountError = uiState.errorMessage != null

    AppSheetModal(
        title = "Bayar utang",
        subtitle = "Konfirmasi dan catat pelunasan faktur supplier",
        onDismiss = { if (!uiState.isSubmittingPayment) onDismiss() },
        dismissOnClickOutside = !uiState.isSubmittingPayment,
        maxPhoneHeightFraction = 0.85f,
        footer = { isTablet ->
            AppSheetFooter(
                isTablet = isTablet,
                primaryText = "Simpan",
                onPrimaryClick = onSubmit,
                secondaryText = "Batal",
                onSecondaryClick = onDismiss,
                primaryEnabled = !uiState.isSubmittingPayment,
                secondaryEnabled = !uiState.isSubmittingPayment,
                isLoading = uiState.isSubmittingPayment
            )
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Section 1: Supplier & Tagihan
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Supplier & tagihan",
                    style = ownerTextStyle(14.sp, 20.sp, FontWeight.SemiBold, Ink)
                )

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = SurfaceWhite,
                    border = BorderStroke(1.dp, OwnerBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(BrandTint),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Outlined.Storefront,
                                contentDescription = null,
                                tint = Brand,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = payable.supplierName,
                                style = ownerTextStyle(14.sp, 20.sp, FontWeight.SemiBold, Ink),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(3.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .background(OwnerAmberInk, CircleShape)
                                )
                                Text(
                                    text = "Sisa utang: ",
                                    style = ownerTextStyle(12.sp, 16.sp, FontWeight.Normal, Muted)
                                )
                                Text(
                                    text = payable.remainingAmount.currencyText(),
                                    style = ownerTextStyle(12.sp, 16.sp, FontWeight.Bold, Ink, tabularNumbers = true)
                                )
                            }
                        }
                    }
                }
            }

            // Section 2: Nominal Pembayaran
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Nominal pembayaran",
                    style = ownerTextStyle(14.sp, 20.sp, FontWeight.SemiBold, Ink)
                )

                OutlinedTextField(
                    value = uiState.paymentAmountInput,
                    onValueChange = onAmountChanged,
                    placeholder = {
                        Text("0", style = ownerTextStyle(18.sp, 22.sp, FontWeight.Bold, Muted.copy(alpha = 0.5f)))
                    },
                    leadingIcon = {
                        Text(
                            text = "Rp",
                            style = ownerTextStyle(18.sp, 22.sp, FontWeight.Bold, Muted),
                            modifier = Modifier.padding(start = 14.dp, end = 4.dp)
                        )
                    },
                    textStyle = ownerTextStyle(18.sp, 22.sp, FontWeight.Bold, Ink, tabularNumbers = true),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = isAmountError,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = if (isAmountError) FieldErrorColor else Brand,
                        unfocusedBorderColor = if (isAmountError) FieldErrorColor else OwnerBorder,
                        focusedContainerColor = SurfaceWhite,
                        unfocusedContainerColor = SurfaceWhite,
                        errorBorderColor = FieldErrorColor,
                        errorContainerColor = SurfaceWhite
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                if (isAmountError && !uiState.errorMessage.isNullOrBlank()) {
                    Text(
                        text = uiState.errorMessage,
                        style = ownerTextStyle(12.sp, 16.sp, FontWeight.Medium, FieldErrorColor),
                        modifier = Modifier.padding(start = 4.dp)
                    )
                }

                // Preset amount buttons
                val remaining = payable.remainingAmount
                val remLong = remaining.toLong()
                val p1 = when {
                    remLong <= 50_000 -> 10_000L
                    remLong <= 100_000 -> 25_000L
                    remLong <= 500_000 -> 100_000L
                    remLong <= 1_000_000 -> 250_000L
                    else -> (remLong * 25 / 100 / 50_000) * 50_000L
                }
                val p2 = when {
                    remLong <= 50_000 -> 25_000L
                    remLong <= 100_000 -> 50_000L
                    remLong <= 500_000 -> 250_000L
                    remLong <= 1_000_000 -> 500_000L
                    else -> (remLong * 50 / 100 / 50_000) * 50_000L
                }
                val presetOptions = listOf(p1, p2).filter { it in 1 until remLong }.distinct()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    presetOptions.forEach { presetVal ->
                        val isSelected = uiState.paymentAmountInput == presetVal.toString()
                        Surface(
                            onClick = { onAmountChanged(presetVal.toString()) },
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp),
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) BrandTint else ChipBg,
                            border = BorderStroke(1.dp, if (isSelected) Brand else OwnerBorder)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                Text(
                                    text = BigDecimal(presetVal).currencyText(),
                                    style = ownerTextStyle(
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isSelected) Brand else Ink
                                    )
                                )
                            }
                        }
                    }

                    // Lunas button
                    val isLunas = parseWholeRupiahOrExactRemainingInput(
                        uiState.paymentAmountInput,
                        remaining
                    )?.compareTo(remaining) == 0
                    Surface(
                        onClick = { onAmountChanged(payable.remainingAmount.toInputText()) },
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp),
                        shape = RoundedCornerShape(10.dp),
                        color = if (isLunas) BrandTint else ChipBg,
                        border = BorderStroke(1.dp, if (isLunas) Brand else OwnerBorder)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isLunas) {
                                Icon(
                                    Icons.Outlined.Check,
                                    contentDescription = null,
                                    tint = Brand,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                            }
                            Text(
                                text = "Lunas",
                                style = ownerTextStyle(
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isLunas) Brand else Ink
                                )
                            )
                        }
                    }
                }
            }

            // Section 3: Metode Pembayaran
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Metode pembayaran",
                    style = ownerTextStyle(14.sp, 20.sp, FontWeight.SemiBold, Ink)
                )

                PaymentMethodCards(
                    selected = uiState.paymentMethod,
                    onSelect = onMethodChanged
                )
            }

            // Section 4: Referensi Pembayaran (opsional)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Referensi pembayaran",
                        style = ownerTextStyle(14.sp, 20.sp, FontWeight.SemiBold, Ink)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "(opsional)",
                        style = ownerTextStyle(12.sp, 16.sp, FontWeight.Normal, Muted)
                    )
                }

                OutlinedTextField(
                    value = uiState.referenceInput,
                    onValueChange = onReferenceChanged,
                    placeholder = {
                        Text("Contoh: TF-BCA-982312", style = ownerTextStyle(13.sp, 18.sp, FontWeight.Normal, Muted))
                    },
                    textStyle = ownerTextStyle(14.sp, 20.sp, FontWeight.Normal, Ink),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Brand,
                        unfocusedBorderColor = OwnerBorder,
                        focusedContainerColor = SurfaceWhite,
                        unfocusedContainerColor = SurfaceWhite
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Section 5: Catatan (opsional)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Catatan",
                        style = ownerTextStyle(14.sp, 20.sp, FontWeight.SemiBold, Ink)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "(opsional)",
                        style = ownerTextStyle(12.sp, 16.sp, FontWeight.Normal, Muted)
                    )
                }

                OutlinedTextField(
                    value = uiState.notesInput,
                    onValueChange = onNotesChanged,
                    placeholder = {
                        Text("Tulis keterangan tambahan di sini...", style = ownerTextStyle(13.sp, 18.sp, FontWeight.Normal, Muted))
                    },
                    textStyle = ownerTextStyle(14.sp, 20.sp, FontWeight.Normal, Ink),
                    minLines = 2,
                    maxLines = 3,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Brand,
                        unfocusedBorderColor = OwnerBorder,
                        focusedContainerColor = SurfaceWhite,
                        unfocusedContainerColor = SurfaceWhite
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun PaymentMethodCards(
    selected: SupplierPaymentMethod,
    onSelect: (SupplierPaymentMethod) -> Unit
) {
    val methods = listOf(
        SupplierPaymentMethod.Cash to ("Tunai" to "Bayar kasir"),
        SupplierPaymentMethod.Transfer to ("Transfer" to "Rekening bank"),
        SupplierPaymentMethod.Qris to ("QRIS" to "Scan barcode")
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        methods.forEach { (method, info) ->
            val isSelected = method == selected
            Surface(
                onClick = { onSelect(method) },
                modifier = Modifier
                    .weight(1f)
                    .height(64.dp),
                shape = RoundedCornerShape(12.dp),
                color = if (isSelected) BrandTint else SurfaceWhite,
                border = BorderStroke(1.dp, if (isSelected) Brand else OwnerBorder)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = info.first,
                            style = ownerTextStyle(
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                color = if (isSelected) Brand else Ink
                            )
                        )
                        if (isSelected) {
                            Icon(
                                Icons.Outlined.Check,
                                contentDescription = null,
                                tint = Brand,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    Text(
                        text = info.second,
                        style = ownerTextStyle(11.sp, 14.sp, FontWeight.Normal, Muted),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
