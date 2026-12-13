package com.tbterminal.app.ui.dashboard.owner

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tbterminal.app.ui.products.ProductFormInput
import com.tbterminal.app.ui.theme.Brand
import com.tbterminal.app.ui.theme.BrandTint
import com.tbterminal.app.ui.theme.Ink
import com.tbterminal.app.ui.theme.Muted
import com.tbterminal.app.ui.theme.OwnerBorder
import com.tbterminal.app.ui.theme.SurfaceWhite

@Composable
internal fun OwnerProductCatalogDiscountSection(
    input: ProductFormInput,
    isBusy: Boolean,
    onInputChanged: (ProductFormInput) -> Unit,
) {
    val selectedType = input.catalogDiscountType
    val options = listOf(
        null to "Tidak ada",
        "PERCENTAGE" to "Persen (%)",
        "FIXED_AMOUNT" to "Nominal (Rp)",
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "Diskon katalog (opsional)",
            style = ownerTextStyle(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
                color = Muted,
            ),
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { (typeValue, label) ->
                val selected = selectedType == typeValue
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) BrandTint else SurfaceWhite)
                        .border(1.dp, if (selected) Brand else OwnerBorder, RoundedCornerShape(10.dp))
                        .clickable(enabled = !isBusy, role = Role.RadioButton) {
                            onInputChanged(
                                input.copy(
                                    catalogDiscountType = typeValue,
                                    catalogDiscountValue = if (typeValue == null) "" else input.catalogDiscountValue,
                                )
                            )
                        }
                        .padding(horizontal = 8.dp, vertical = 10.dp)
                        .testTag("product-form-discount-type-${typeValue ?: "NONE"}"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = ownerTextStyle(
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) Brand else Ink,
                        ),
                    )
                }
            }
        }

        if (selectedType != null) {
            Spacer(modifier = Modifier.height(12.dp))
            FormField(
                label = if (selectedType == "PERCENTAGE") "Persentase diskon (%)" else "Nominal diskon (Rp)",
                value = input.catalogDiscountValue,
                onValueChange = { raw ->
                    val cleaned = if (selectedType == "PERCENTAGE") {
                        sanitizeOwnerProductDecimalInput(raw)
                    } else {
                        raw.filter(Char::isDigit)
                    }
                    onInputChanged(input.copy(catalogDiscountValue = cleaned))
                },
                placeholder = if (selectedType == "PERCENTAGE") "10" else "5000",
                prefixText = if (selectedType == "FIXED_AMOUNT") "Rp" else null,
                enabled = !isBusy,
                tabularNumbers = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (selectedType == "PERCENTAGE") KeyboardType.Decimal else KeyboardType.Number
                ),
                testTag = "product-form-discount-value",
            )
        }
    }
}
