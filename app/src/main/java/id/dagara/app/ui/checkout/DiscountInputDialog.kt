package id.dagara.app.ui.checkout

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.CheckoutDiscount
import id.dagara.app.data.model.DiscountType
import id.dagara.app.ui.common.parseWholeRupiahInput
import id.dagara.app.ui.common.sanitizeWholeRupiahInput
import id.dagara.app.ui.common.toWholeRupiahInputText
import id.dagara.app.ui.components.AppModalPrimaryButton
import id.dagara.app.ui.components.AppModalSecondaryButton
import id.dagara.app.ui.components.AppSheetFooterContainer
import id.dagara.app.ui.components.AppSheetModal
import id.dagara.app.ui.dashboard.owner.OWNER_FILTER_MAX_PHONE_HEIGHT_FRACTION
import id.dagara.app.ui.dashboard.owner.ownerTextStyle
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.BrandTint
import id.dagara.app.ui.theme.ChipBg
import id.dagara.app.ui.theme.FieldErrorColor
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OwnerBorder
import id.dagara.app.ui.theme.OwnerDivider
import id.dagara.app.ui.theme.SurfaceWhite
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

internal fun parseDiscountInputValue(type: DiscountType, raw: String): BigDecimal? {
    return when (type) {
        DiscountType.FIXED_AMOUNT -> parseWholeRupiahInput(raw)
        DiscountType.PERCENTAGE -> raw.trim().replace(',', '.').toBigDecimalOrNull()
    }
}

internal fun sanitizeDiscountInput(type: DiscountType, raw: String): String {
    return when (type) {
        DiscountType.FIXED_AMOUNT -> sanitizeWholeRupiahInput(raw)
        DiscountType.PERCENTAGE -> raw.filter { char -> char.isDigit() || char == '.' || char == ',' }
    }
}

internal fun formatInitialDiscountInput(initialValue: CheckoutDiscount?): String {
    initialValue ?: return ""
    return when (initialValue.type) {
        DiscountType.FIXED_AMOUNT -> initialValue.value.toWholeRupiahInputText()
        DiscountType.PERCENTAGE -> initialValue.value.stripTrailingZeros().toPlainString()
    }
}

@Composable
fun DiscountInputDialog(
    title: String,
    baseAmount: BigDecimal,
    initialValue: CheckoutDiscount?,
    onDismiss: () -> Unit,
    onApply: (CheckoutDiscount?) -> Unit
) {
    var type by remember(initialValue) { mutableStateOf(initialValue?.type ?: DiscountType.PERCENTAGE) }
    var valueInput by remember(initialValue) {
        mutableStateOf(formatInitialDiscountInput(initialValue))
    }
    var error by remember { mutableStateOf<String?>(null) }

    fun apply() {
        val value = parseDiscountInputValue(type, valueInput)
        if (value == null) {
            error = "Masukkan nilai diskon yang valid."
            return
        }
        val discount = CheckoutDiscount(type, value)
        val validation = validateCheckoutDiscount(baseAmount, discount)
        if (validation != null) {
            error = validation
            return
        }
        onApply(discount.takeUnless { it.value.compareTo(BigDecimal.ZERO) == 0 })
    }

    val parsedValue = parseDiscountInputValue(type, valueInput)
    val previewCut: BigDecimal? = if (parsedValue != null && parsedValue > BigDecimal.ZERO) {
        if (type == DiscountType.PERCENTAGE) {
            baseAmount.multiply(parsedValue).divide(BigDecimal(100), 2, RoundingMode.HALF_UP)
        } else {
            parsedValue
        }
    } else null
    val previewFinal: BigDecimal? = previewCut?.let {
        baseAmount.subtract(it).coerceAtLeast(BigDecimal.ZERO)
    }
    val subtitle = if (title.contains("Nota", ignoreCase = true) || title.contains("Transaksi", ignoreCase = true)) {
        "Atur potongan harga untuk total belanja nota kasir"
    } else {
        "Atur potongan harga khusus untuk baris item ini"
    }

    AppSheetModal(
        title = title,
        subtitle = subtitle,
        onDismiss = onDismiss,
        maxPhoneHeightFraction = OWNER_FILTER_MAX_PHONE_HEIGHT_FRACTION,
        footer = { isTablet ->
            AppSheetFooterContainer(isTablet = isTablet) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AppModalSecondaryButton(
                        text = "Batal",
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    )
                    AppModalPrimaryButton(
                        text = "Terapkan diskon",
                        onClick = ::apply,
                        modifier = Modifier.weight(2f)
                    )
                }
                if (initialValue != null) {
                    AppModalSecondaryButton(
                        text = "Hapus diskon",
                        onClick = { onApply(null) },
                        textColor = FieldErrorColor,
                        borderColor = FieldErrorColor.copy(alpha = 0.35f),
                        height = 48.dp,
                        cornerRadius = 14.dp,
                        fontSize = 15.sp,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = ChipBg,
                border = BorderStroke(1.dp, OwnerBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Dasar nilai belanja",
                            style = ownerTextStyle(fontSize = 12.sp, lineHeight = 16.sp, color = Muted)
                        )
                        Text(
                            text = formatRupiah(baseAmount),
                            style = ownerTextStyle(fontSize = 13.5.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, color = Ink, tabularNumbers = true)
                        )
                    }

                    if (previewCut != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Potongan diskon:",
                                style = ownerTextStyle(fontSize = 12.sp, lineHeight = 16.sp, color = Brand)
                            )
                            Text(
                                text = "- ${formatRupiah(previewCut)}",
                                style = ownerTextStyle(fontSize = 13.5.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, color = Brand, tabularNumbers = true)
                            )
                        }

                        HorizontalDivider(
                            color = OwnerDivider,
                            thickness = 1.dp,
                            modifier = Modifier.padding(vertical = 2.dp)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Total setelah diskon:",
                                style = ownerTextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                            )
                            Text(
                                text = formatRupiah(previewFinal ?: baseAmount),
                                style = ownerTextStyle(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, color = Brand, tabularNumbers = true)
                            )
                        }
                    }
                }
            }

            if (!error.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(FieldErrorColor.copy(alpha = 0.08f))
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = error!!,
                        style = ownerTextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, color = FieldErrorColor)
                    )
                }
            }

            Box(modifier = Modifier.fillMaxWidth()) {
                HorizontalDivider(
                    modifier = Modifier.align(Alignment.BottomCenter),
                    color = OwnerDivider,
                    thickness = 1.dp
                )
                val isPercent = type == DiscountType.PERCENTAGE
                Row(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable {
                                type = DiscountType.PERCENTAGE
                                error = null
                            }
                            .padding(top = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Persentase (%)",
                            style = ownerTextStyle(
                                fontSize = 13.5.sp,
                                lineHeight = 18.sp,
                                fontWeight = if (isPercent) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (isPercent) Brand else Muted
                            ),
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.dp)
                                .background(if (isPercent) Brand else Color.Transparent)
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable {
                                type = DiscountType.FIXED_AMOUNT
                                error = null
                            }
                            .padding(top = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Nominal rupiah (Rp)",
                            style = ownerTextStyle(
                                fontSize = 13.5.sp,
                                lineHeight = 18.sp,
                                fontWeight = if (!isPercent) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (!isPercent) Brand else Muted
                            ),
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.dp)
                                .background(if (!isPercent) Brand else Color.Transparent)
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val inputLabel = if (type == DiscountType.PERCENTAGE) "Besaran persen diskon (%) *" else "Nominal diskon (Rp) *"
                Text(
                    text = inputLabel,
                    style = ownerTextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                )

                OutlinedTextField(
                    value = valueInput,
                    onValueChange = { input ->
                        valueInput = sanitizeDiscountInput(type, input)
                        error = null
                    },
                    placeholder = {
                        val ph = if (type == DiscountType.PERCENTAGE) "Contoh: 10 (untuk 10%)" else "Contoh: 15000 (untuk Rp 15.000)"
                        Text(ph, style = ownerTextStyle(fontSize = 13.sp, lineHeight = 18.sp, color = Muted))
                    },
                    prefix = {
                        Text(
                            text = if (type == DiscountType.PERCENTAGE) "% " else "Rp ",
                            style = ownerTextStyle(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, color = Brand)
                        )
                    },
                    trailingIcon = {
                        if (valueInput.isNotBlank()) {
                            IconButton(onClick = { valueInput = ""; error = null }) {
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
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { apply() })
                )
            }

            val presets = if (type == DiscountType.PERCENTAGE) {
                listOf("5", "10", "15", "20")
            } else {
                when {
                    baseAmount >= BigDecimal(100_000) -> listOf("10000", "25000", "50000", "100000")
                    baseAmount >= BigDecimal(50_000) -> listOf("5000", "10000", "15000", "20000")
                    else -> listOf("2000", "5000", "10000", "15000")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                presets.forEach { preset ->
                    val isSelected = valueInput == preset
                    Surface(
                        onClick = {
                            valueInput = preset
                            error = null
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) BrandTint else SurfaceWhite,
                        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, if (isSelected) Brand else OwnerBorder),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            val presetLabel = if (type == DiscountType.PERCENTAGE) {
                                "$preset%"
                            } else {
                                val num = preset.toLongOrNull() ?: 0L
                                "Rp ${DecimalFormat("#,##0", DecimalFormatSymbols(Locale.forLanguageTag("id-ID"))).format(num)}"
                            }
                            Text(
                                text = presetLabel,
                                style = ownerTextStyle(
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (isSelected) Brand else Ink,
                                    tabularNumbers = true
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}

