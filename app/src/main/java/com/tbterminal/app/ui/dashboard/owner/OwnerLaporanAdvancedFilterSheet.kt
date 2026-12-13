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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tbterminal.app.data.repository.v1.ReportFilterOption
import com.tbterminal.app.ui.components.AppSheetModal
import com.tbterminal.app.ui.theme.Brand
import com.tbterminal.app.ui.theme.BrandTint
import com.tbterminal.app.ui.theme.Ink
import com.tbterminal.app.ui.theme.OnBrand
import com.tbterminal.app.ui.theme.OwnerBorder
import com.tbterminal.app.ui.theme.OwnerTextMuted
import com.tbterminal.app.ui.theme.SurfaceWhite

@Composable
internal fun OwnerLaporanAdvancedFilterSheet(
    mode: LaporanReportMode,
    outlets: List<ReportFilterOption>,
    cashiers: List<ReportFilterOption>,
    terminals: List<ReportFilterOption>,
    customers: List<ReportFilterOption>,
    categories: List<ReportFilterOption>,
    products: List<ReportFilterOption>,
    selectedOutletId: String?,
    selectedCashierId: String?,
    selectedTerminalId: String?,
    selectedCustomerId: String?,
    selectedCategoryId: String?,
    selectedProductId: String?,
    selectedPaymentMethod: String?,
    selectedSessionStatus: String?,
    onApplySalesFilter: (
        outletId: String?,
        cashierId: String?,
        customerId: String?,
        productId: String?,
        categoryId: String?,
        paymentMethod: String?,
    ) -> Unit,
    onApplyCashSessionFilter: (
        outletId: String?,
        cashierId: String?,
        terminalId: String?,
        status: String?,
    ) -> Unit,
    onDismiss: () -> Unit,
) {
    var outletId by remember(selectedOutletId) { mutableStateOf(selectedOutletId) }
    var cashierId by remember(selectedCashierId) { mutableStateOf(selectedCashierId) }
    var terminalId by remember(selectedTerminalId) { mutableStateOf(selectedTerminalId) }
    var customerId by remember(selectedCustomerId) { mutableStateOf(selectedCustomerId) }
    var categoryId by remember(selectedCategoryId) { mutableStateOf(selectedCategoryId) }
    var productId by remember(selectedProductId) { mutableStateOf(selectedProductId) }
    var paymentMethod by remember(selectedPaymentMethod) { mutableStateOf(selectedPaymentMethod) }
    var sessionStatus by remember(selectedSessionStatus) { mutableStateOf(selectedSessionStatus) }

    AppSheetModal(
        title = if (mode == LaporanReportMode.SESI_KAS) "Filter laporan sesi kas" else "Filter laporan penjualan",
        subtitle = "Saring data laporan langsung dari server",
        onDismiss = onDismiss,
        maxPhoneHeightFraction = 0.85f,
        scrimTestTag = "reports-adv-filter-scrim",
        sheetTestTag = "reports-adv-filter-sheet",
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (outlets.isNotEmpty()) {
                OptionChipStrip(
                    title = "Outlet",
                    options = outlets,
                    selectedId = outletId,
                    onSelect = { outletId = it },
                )
            }
            if (cashiers.isNotEmpty()) {
                OptionChipStrip(
                    title = "Kasir",
                    options = cashiers,
                    selectedId = cashierId,
                    onSelect = { cashierId = it },
                )
            }
            if (mode == LaporanReportMode.SESI_KAS) {
                if (terminals.isNotEmpty()) {
                    OptionChipStrip(
                        title = "Terminal",
                        options = terminals,
                        selectedId = terminalId,
                        onSelect = { terminalId = it },
                    )
                }
                OptionChipStrip(
                    title = "Status sesi",
                    options = listOf(
                        ReportFilterOption("OPEN", "Terbuka"),
                        ReportFilterOption("CLOSED", "Ditutup"),
                    ),
                    selectedId = sessionStatus,
                    onSelect = { sessionStatus = it },
                )
            } else {
                OptionChipStrip(
                    title = "Metode pembayaran",
                    options = listOf(
                        ReportFilterOption("CASH", "Tunai"),
                        ReportFilterOption("TRANSFER", "Transfer"),
                        ReportFilterOption("QRIS", "QRIS"),
                    ),
                    selectedId = paymentMethod,
                    onSelect = { paymentMethod = it },
                )
                if (categories.isNotEmpty()) {
                    OptionChipStrip(
                        title = "Kategori produk",
                        options = categories,
                        selectedId = categoryId,
                        onSelect = { categoryId = it },
                    )
                }
                if (customers.isNotEmpty()) {
                    OptionChipStrip(
                        title = "Pelanggan",
                        options = customers,
                        selectedId = customerId,
                        onSelect = { customerId = it },
                    )
                }
                if (products.isNotEmpty()) {
                    OptionChipStrip(
                        title = "Produk",
                        options = products,
                        selectedId = productId,
                        onSelect = { productId = it },
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        if (mode == LaporanReportMode.SESI_KAS) {
                            onApplyCashSessionFilter(null, null, null, null)
                        } else {
                            onApplySalesFilter(null, null, null, null, null, null)
                        }
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) {
                    Text("Reset")
                }
                Button(
                    onClick = {
                        if (mode == LaporanReportMode.SESI_KAS) {
                            onApplyCashSessionFilter(outletId, cashierId, terminalId, sessionStatus)
                        } else {
                            onApplySalesFilter(outletId, cashierId, customerId, productId, categoryId, paymentMethod)
                        }
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Brand, contentColor = OnBrand),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("reports-adv-filter-apply"),
                ) {
                    Text("Terapkan")
                }
            }
        }
    }
}

@Composable
private fun OptionChipStrip(
    title: String,
    options: List<ReportFilterOption>,
    selectedId: String?,
    onSelect: (String?) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = ownerTextStyle(12.5.sp, 17.sp, FontWeight.SemiBold, OwnerTextMuted),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChipPill(
                label = "Semua",
                selected = selectedId == null,
                onClick = { onSelect(null) },
            )
            options.forEach { opt ->
                FilterChipPill(
                    label = opt.label,
                    selected = selectedId == opt.id,
                    onClick = { onSelect(if (selectedId == opt.id) null else opt.id) },
                )
            }
        }
    }
}

@Composable
private fun FilterChipPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .heightIn(min = 36.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(if (selected) BrandTint else SurfaceWhite)
            .border(1.dp, if (selected) Brand else OwnerBorder, RoundedCornerShape(999.dp))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = ownerTextStyle(
                12.5.sp,
                17.sp,
                if (selected) FontWeight.SemiBold else FontWeight.Normal,
                if (selected) Brand else Ink,
            ),
        )
    }
}
