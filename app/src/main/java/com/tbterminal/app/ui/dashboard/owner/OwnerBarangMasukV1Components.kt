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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tbterminal.app.data.model.OutletSummary
import com.tbterminal.app.data.model.ProductStock
import com.tbterminal.app.ui.incominggoods.PurchaseDraftLine
import com.tbterminal.app.ui.theme.Brand
import com.tbterminal.app.ui.theme.BrandTint
import com.tbterminal.app.ui.theme.FieldErrorColor
import com.tbterminal.app.ui.theme.Ink
import com.tbterminal.app.ui.theme.Muted
import com.tbterminal.app.ui.theme.OwnerBorder
import com.tbterminal.app.ui.theme.SurfaceWhite

@Composable
internal fun OwnerBarangMasukV1Controls(
    outlets: List<OutletSummary>,
    selectedOutletId: String?,
    selectedProduct: ProductStock?,
    selectedUnitId: String?,
    draftItems: List<PurchaseDraftLine>,
    canAddDraftLine: Boolean,
    onOutletSelected: (String) -> Unit,
    onUnitSelected: (String?) -> Unit,
    onAddDraftLineClick: () -> Unit,
    onRemoveDraftLineClick: (Int) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        if (outlets.size > 1) {
            SectionTitle(text = "Outlet tujuan")
            OwnerStockOutletChipStrip(
                outlets = outlets,
                selectedOutletId = selectedOutletId,
                onSelectOutlet = onOutletSelected,
            )
            Spacer(modifier = Modifier.height(16.dp))
        }

        val product = selectedProduct
        val hasSecondary = product != null && !product.secondaryUnitId.isNullOrBlank() && !product.secondaryUnitName.isNullOrBlank()
        if (product != null && hasSecondary) {
            val baseLabel = product.unitName.ifBlank { "Satuan dasar" }
            val secLabel = product.secondaryUnitName.orEmpty()
            val baseId = product.baseUnitId
            val secId = product.secondaryUnitId
            val isSecondary = selectedUnitId != null && selectedUnitId == secId
            Text(
                text = "Satuan beli",
                style = ownerTextStyle(13.sp, 18.sp, FontWeight.Medium, Muted),
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                UnitToggleChip(
                    label = baseLabel,
                    selected = !isSecondary,
                    testTag = "barang-masuk-unit-base",
                    onClick = { onUnitSelected(baseId) },
                    modifier = Modifier.weight(1f),
                )
                UnitToggleChip(
                    label = secLabel,
                    selected = isSecondary,
                    testTag = "barang-masuk-unit-secondary",
                    onClick = { onUnitSelected(secId) },
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        if (canAddDraftLine) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(BrandTint)
                    .border(1.dp, Brand.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                    .clickable(role = Role.Button, onClick = onAddDraftLineClick)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .testTag("barang-masuk-add-draft-item"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "+ Tambah ke daftar item",
                    style = ownerTextStyle(14.sp, 18.sp, FontWeight.SemiBold, Brand),
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        if (draftItems.isNotEmpty()) {
            Text(
                text = "Daftar item pembelian (${draftItems.size})",
                style = ownerTextStyle(13.sp, 18.sp, FontWeight.SemiBold, Ink),
            )
            Spacer(modifier = Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                draftItems.forEachIndexed { index, line ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(SurfaceWhite)
                            .border(1.dp, OwnerBorder, RoundedCornerShape(12.dp))
                            .padding(12.dp)
                            .testTag("barang-masuk-draft-item-$index"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = line.productName,
                                style = ownerTextStyle(14.sp, 18.sp, FontWeight.SemiBold, Ink),
                            )
                            Text(
                                text = "${line.qty.stripTrailingZeros().toPlainString()} ${line.unitLabel} \u00D7 ${formatRupiahWhole(line.unitCost)} = ${formatRupiahWhole(line.subtotal)}",
                                style = ownerTextStyle(12.sp, 16.sp, FontWeight.Normal, Muted, tabularNumbers = true),
                            )
                        }
                        Text(
                            text = "Hapus",
                            style = ownerTextStyle(12.sp, 16.sp, FontWeight.SemiBold, FieldErrorColor),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(role = Role.Button) { onRemoveDraftLineClick(index) }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                .testTag("barang-masuk-remove-draft-$index"),
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun UnitToggleChip(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .heightIn(min = 42.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) BrandTint else SurfaceWhite)
            .border(1.dp, if (selected) Brand else OwnerBorder, RoundedCornerShape(10.dp))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = ownerTextStyle(13.sp, 18.sp, if (selected) FontWeight.SemiBold else FontWeight.Normal, if (selected) Brand else Ink),
        )
    }
}
