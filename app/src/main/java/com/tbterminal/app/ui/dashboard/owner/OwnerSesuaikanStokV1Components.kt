package com.tbterminal.app.ui.dashboard.owner

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tbterminal.app.data.model.OutletSummary
import com.tbterminal.app.data.model.StockAdjustment
import com.tbterminal.app.ui.stockopname.StockOpnameUiState
import com.tbterminal.app.ui.theme.Brand
import com.tbterminal.app.ui.theme.BrandTint
import com.tbterminal.app.ui.theme.FieldErrorColor
import com.tbterminal.app.ui.theme.Ink
import com.tbterminal.app.ui.theme.OwnerBorder
import com.tbterminal.app.ui.theme.SurfaceWhite
import java.time.LocalDate

@Composable
internal fun OwnerStockOutletChipStrip(
    outlets: List<OutletSummary>,
    selectedOutletId: String?,
    onSelectOutlet: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (outlets.size <= 1) return
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        outlets.forEach { outlet ->
            val selected = outlet.id == selectedOutletId
            Box(
                modifier = Modifier
                    .heightIn(min = 38.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (selected) BrandTint else SurfaceWhite)
                    .border(1.dp, if (selected) Brand else OwnerBorder, RoundedCornerShape(999.dp))
                    .clickable(role = Role.Tab) { onSelectOutlet(outlet.id) }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
                    .testTag("stock-outlet-chip-${outlet.id}"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = outlet.name,
                    style = ownerTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) Brand else Ink,
                    ),
                )
            }
        }
    }
}

@Composable
internal fun OwnerOpnameV1FormExtras(
    uiState: StockOpnameUiState,
    onUnitCostChange: (String) -> Unit,
    onOpeningDateFieldClick: () -> Unit,
) {
    if (!uiState.versionConflictMessage.isNullOrBlank()) {
        Spacer(modifier = Modifier.height(14.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(FieldErrorColor.copy(alpha = 0.08f))
                .border(1.dp, FieldErrorColor.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                .padding(12.dp)
                .testTag("stock-adjustment-version-conflict"),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = "Konflik versi stok",
                style = ownerTextStyle(13.sp, 18.sp, FontWeight.SemiBold, FieldErrorColor),
            )
            Text(
                text = uiState.versionConflictMessage,
                style = ownerTextStyle(13.sp, 18.sp, FontWeight.Normal, Ink),
            )
        }
    }

    if (uiState.requiresUnitCostForOpening || uiState.allowsOptionalUnitCost) {
        Spacer(modifier = Modifier.height(20.dp))
        val isOpening = uiState.requiresUnitCostForOpening
        val helper = if (isOpening) {
            "Wajib untuk menghitung valuasi awal persediaan."
        } else {
            val currentAvg = uiState.selectedProduct?.effectiveAvgCost
            if (currentAvg != null) {
                "Kosongkan untuk pakai HPP rata-rata saat ini (${formatRupiahWhole(currentAvg)})."
            } else {
                "Opsional. Kosongkan untuk memakai HPP rata-rata saat ini."
            }
        }
        FormField(
            label = if (isOpening) "HPP per unit" else "HPP per unit (penambahan stok)",
            optional = !isOpening,
            value = uiState.unitCostInput,
            onValueChange = onUnitCostChange,
            placeholder = "0",
            prefixText = "Rp",
            helperText = helper,
            tabularNumbers = true,
            visualTransformation = if (uiState.unitCostInput.isNotEmpty() && uiState.unitCostInput.all(Char::isDigit)) {
                ThousandSeparatorVisualTransformation
            } else {
                VisualTransformation.None
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            testTag = "stock-adjustment-unit-cost-input",
        )
    }

    if (uiState.adjustmentType == com.tbterminal.app.ui.stockopname.StockAdjustmentType.OPENING_BALANCE) {
        Spacer(modifier = Modifier.height(20.dp))
        val parsedDate = remember(uiState.openingDateInput) {
            runCatching { LocalDate.parse(uiState.openingDateInput) }.getOrNull()
        }
        val dateError = if (parsedDate == null) "Tanggal saldo awal wajib dipilih." else null
        DateReadOnlyField(
            label = "Tanggal saldo awal",
            displayValue = parsedDate?.let(::formatIndonesianDateShort)
                ?: uiState.openingDateInput.takeIf { it.isNotBlank() },
            placeholder = "Pilih tanggal saldo awal",
            helperText = if (dateError == null) "Tanggal berlaku: ${uiState.openingDateInput}" else null,
            errorText = dateError,
            onClick = onOpeningDateFieldClick,
            testTag = "stock-adjustment-opening-date",
        )
    }
}

internal fun resolveOpnameReasonWithAdj(latestAdjustment: StockAdjustment): String {
    val base = latestAdjustment.reason.trim()
        .ifEmpty { latestAdjustment.adjustmentTypeLabel.trim() }
        .ifEmpty { "\u2014" }
    val adjNumber = latestAdjustment.adjustmentNumber?.trim()?.takeIf(String::isNotEmpty)
    return if (adjNumber != null && !base.contains(adjNumber)) {
        "$adjNumber \u00B7 $base"
    } else {
        base
    }
}
