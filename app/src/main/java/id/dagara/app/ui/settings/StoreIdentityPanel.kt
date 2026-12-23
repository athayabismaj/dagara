package id.dagara.app.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.PointOfSale
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.DocumentSettingsValidator

private val StoreBrand500 = Color(0xFF256B57)
private val StoreBrand100 = Color(0xFFE8F2EE)
private val StoreBrand50 = Color(0xFFF2F7F5)
private val StoreSlate900 = Color(0xFF0F172A)
private val StoreSlate700 = Color(0xFF334155)
private val StoreSlate600 = Color(0xFF475569)
private val StoreSlate500 = Color(0xFF64748B)
private val StoreSlate400 = Color(0xFF94A3B8)
private val StoreSlate200 = Color(0xFFE2E8F0)

data class DocumentSettingsActions(
    val state: DocumentSettingsUiState,
    val onRetry: () -> Unit,
    val onInvoiceFooterChanged: (String) -> Unit,
    val onAddTerm: () -> Unit,
    val onUpdateTerm: (Int, String) -> Unit,
    val onRemoveTerm: (Int) -> Unit,
    val onAddFleet: () -> Unit,
    val onUpdateFleet: (Int, String) -> Unit,
    val onRemoveFleet: (Int) -> Unit,
    val onAddInstruction: () -> Unit,
    val onUpdateInstruction: (Int, String) -> Unit,
    val onRemoveInstruction: (Int) -> Unit,
    val onSave: () -> Unit,
)

@Composable
internal fun StoreIdentityPanel(
    uiState: SettingsUiState,
    wide: Boolean,
    onStoreNameChanged: (String) -> Unit,
    onBranchLabelChanged: (String) -> Unit = {},
    onAddressChanged: (String) -> Unit,
    onPhoneChanged: (String) -> Unit,
    onTaxEnabledChanged: (Boolean) -> Unit,
    onTaxRateChanged: (String) -> Unit,
    onTaxModeChanged: (String) -> Unit,
    onTaxLabelChanged: (String) -> Unit,
    onStoreNpwpChanged: (String) -> Unit,
    onCashierDiscountLimitChanged: (String) -> Unit,
    onCashRoundingUnitChanged: (Int) -> Unit,
    onCashRoundingRuleChanged: (String) -> Unit,
    onOfflinePinValidDaysChanged: (String) -> Unit = {},
    onManagerApprovalTtlChanged: (String) -> Unit = {},
    onUpdateTenantName: ((String) -> Unit)? = null,
    documentSettingsActions: DocumentSettingsActions? = null,
    onSave: () -> Unit,
) {
    var showTaxConfirmDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings-section-store"),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        BusinessProfileAndTimezoneReadOnlyCard(
            tenantName = uiState.tenantName,
            tenantCode = uiState.tenantCode,
            outletCode = uiState.outletCode,
            timezone = uiState.timezone,
            isUpdatingTenantName = uiState.isUpdatingTenantName,
            onUpdateTenantName = onUpdateTenantName,
        )

        // Header Store Profile Preview Banner
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, StoreSlate200),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(modifier = Modifier.size(56.dp)) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(StoreBrand100)
                            .border(1.dp, StoreBrand500.copy(alpha = 0.2f), RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Storefront,
                            contentDescription = null,
                            tint = StoreBrand500,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .align(Alignment.BottomEnd)
                            .clip(CircleShape)
                            .background(StoreBrand500),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = uiState.storeName.ifBlank { "Nama toko belum diatur" },
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = StoreSlate900,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Surface(
                            color = StoreBrand100,
                            shape = RoundedCornerShape(999.dp),
                        ) {
                            Text(
                                text = "Aktif",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = StoreBrand500,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Text(
                        text = "Profil utama & identitas struk kasir",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Normal,
                        color = StoreSlate500,
                    )
                }
            }
        }

        // Form Container
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, StoreSlate200),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFFF4F9F6))
                        .border(1.dp, Color(0xFFDCEBE3), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ReceiptLong,
                        contentDescription = null,
                        tint = StoreBrand500,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "Digunakan otomatis pada kop struk & faktur cetak",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = StoreBrand500,
                    )
                }

                val storeNameError = uiState.fieldErrors["name"]
                val phoneError = uiState.fieldErrors["phone"]
                val addressError = uiState.fieldErrors["address"]
                val taxRateError = uiState.fieldErrors["taxRate"]
                val taxLabelError = uiState.fieldErrors["taxLabel"]
                val npwpError = uiState.fieldErrors["npwp"]
                val branchCount = DocumentSettingsValidator.codePointLength(uiState.branchLabel)
                val branchError = uiState.fieldErrors["branchLabel"]
                    ?: if (branchCount > DocumentSettingsValidator.MAX_BRANCH_LABEL_LENGTH) {
                        "Label cabang maksimal ${DocumentSettingsValidator.MAX_BRANCH_LABEL_LENGTH} karakter."
                    } else null

                if (wide) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        StoreInputField(
                            label = "Nama Toko",
                            value = uiState.storeName,
                            onValueChange = onStoreNameChanged,
                            placeholder = "Masukkan nama toko",
                            leadingIcon = Icons.Outlined.Storefront,
                            isError = storeNameError != null,
                            supportingText = storeNameError,
                            modifier = Modifier.weight(1f).testTag("settings-store-name"),
                        )
                        StoreInputField(
                            label = "Nomor Telepon",
                            value = uiState.phone,
                            onValueChange = onPhoneChanged,
                            placeholder = "Nomor WhatsApp / Kasir",
                            leadingIcon = Icons.Outlined.Phone,
                            isError = phoneError != null,
                            supportingText = phoneError,
                            modifier = Modifier.weight(1f).testTag("settings-store-phone"),
                        )
                    }
                } else {
                    StoreInputField(
                        label = "Nama Toko",
                        value = uiState.storeName,
                        onValueChange = onStoreNameChanged,
                        placeholder = "Masukkan nama toko",
                        leadingIcon = Icons.Outlined.Storefront,
                        isError = storeNameError != null,
                        supportingText = storeNameError,
                        modifier = Modifier.testTag("settings-store-name"),
                    )
                    StoreInputField(
                        label = "Nomor Telepon",
                        value = uiState.phone,
                        onValueChange = onPhoneChanged,
                        placeholder = "Nomor WhatsApp / Kasir",
                        leadingIcon = Icons.Outlined.Phone,
                        isError = phoneError != null,
                        supportingText = phoneError,
                        modifier = Modifier.testTag("settings-store-phone"),
                    )
                }

                StoreInputField(
                    label = "Label cabang (opsional)",
                    value = uiState.branchLabel,
                    onValueChange = onBranchLabelChanged,
                    placeholder = "Contoh: Cabang Bandung",
                    leadingIcon = Icons.Outlined.Storefront,
                    isError = branchError != null,
                    supportingText = branchError
                        ?: "Tampil di bawah nama toko pada faktur & surat jalan ($branchCount/${DocumentSettingsValidator.MAX_BRANCH_LABEL_LENGTH})",
                    modifier = Modifier.testTag("settings-branch-label"),
                )

                StoreInputField(
                    label = "Alamat Toko",
                    value = uiState.address,
                    onValueChange = onAddressChanged,
                    placeholder = "Alamat lengkap toko",
                    leadingIcon = Icons.Outlined.Place,
                    minLines = 2,
                    isError = addressError != null,
                    supportingText = addressError,
                    modifier = Modifier.testTag("settings-store-address"),
                )

                HorizontalDivider(color = StoreSlate200)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f).padding(end = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "Pajak Penjualan (PPN)",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = StoreSlate900,
                        )
                        Text(
                            text = if (uiState.taxEnabled) {
                                "Aktif (${uiState.taxLabel.ifBlank { "PPN" }} ${uiState.taxRateInput.ifBlank { "0" }}% • ${if (uiState.taxMode == "INCLUDE") "Sudah termasuk harga" else "Ditambahkan di akhir"})"
                            } else {
                                "Nonaktif (cocok untuk toko non-PKP)"
                            },
                            fontSize = 12.sp,
                            color = StoreSlate500,
                        )
                    }
                    Switch(
                        checked = uiState.taxEnabled,
                        onCheckedChange = onTaxEnabledChanged,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = StoreBrand500,
                        ),
                    )
                }

                if (uiState.taxEnabled) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Mode Perhitungan Pajak",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = StoreSlate700,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                listOf(
                                    "EXCLUDE" to "Exclude (+ di akhir)",
                                    "INCLUDE" to "Include (Termasuk harga)"
                                ).forEach { (modeKey, modeLabel) ->
                                    val selected = uiState.taxMode == modeKey
                                    Surface(
                                        onClick = { onTaxModeChanged(modeKey) },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (selected) StoreBrand50 else Color(0xFFF8FAFC),
                                        border = BorderStroke(
                                            if (selected) 1.5.dp else 1.dp,
                                            if (selected) StoreBrand500 else StoreSlate200
                                        ),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text(
                                            text = modeLabel,
                                            fontSize = 12.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) StoreBrand500 else StoreSlate600,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            StoreInputField(
                                label = "Tarif (%)",
                                value = uiState.taxRateInput,
                                onValueChange = onTaxRateChanged,
                                placeholder = "11",
                                leadingIcon = Icons.AutoMirrored.Outlined.ReceiptLong,
                                isError = taxRateError != null,
                                supportingText = taxRateError,
                                modifier = Modifier.weight(1f),
                            )
                            StoreInputField(
                                label = "Label Pajak",
                                value = uiState.taxLabel,
                                onValueChange = onTaxLabelChanged,
                                placeholder = "PPN",
                                leadingIcon = Icons.Outlined.Storefront,
                                isError = taxLabelError != null,
                                supportingText = taxLabelError,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        StoreInputField(
                            label = "NPWP Toko (Opsional)",
                            value = uiState.storeNpwp,
                            onValueChange = onStoreNpwpChanged,
                            placeholder = "00.000.000.0-000.000",
                            leadingIcon = Icons.Outlined.PointOfSale,
                            isError = npwpError != null,
                            supportingText = npwpError,
                        )
                    }
                }

                HorizontalDivider(color = StoreSlate200)

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Pembulatan Nominal Tunai",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = StoreSlate900,
                        )
                        Text(
                            text = "Berlaku saat transaksi memakai pembayaran Tunai agar kas laci rapi.",
                            fontSize = 12.sp,
                            color = StoreSlate500,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(
                            0 to "Nonaktif",
                            100 to "Rp 100",
                            500 to "Rp 500",
                            1000 to "Rp 1.000"
                        ).forEach { (unit, label) ->
                            val selected = uiState.cashRoundingUnit == unit
                            Surface(
                                onClick = { onCashRoundingUnitChanged(unit) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) StoreBrand50 else Color(0xFFF8FAFC),
                                border = BorderStroke(
                                    if (selected) 1.5.dp else 1.dp,
                                    if (selected) StoreBrand500 else StoreSlate200
                                ),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) StoreBrand500 else StoreSlate600,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 9.dp),
                                )
                            }
                        }
                    }

                    if (uiState.cashRoundingUnit > 0) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            listOf(
                                "NEAREST" to "Terdekat",
                                "DOWN" to "Ke Bawah",
                                "UP" to "Ke Atas"
                            ).forEach { (ruleKey, ruleLabel) ->
                                val selected = uiState.cashRoundingRule == ruleKey
                                Surface(
                                    onClick = { onCashRoundingRuleChanged(ruleKey) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) StoreBrand50 else Color(0xFFF8FAFC),
                                    border = BorderStroke(
                                        if (selected) 1.5.dp else 1.dp,
                                        if (selected) StoreBrand500 else StoreSlate200
                                    ),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(
                                        text = ruleLabel,
                                        fontSize = 11.5.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) StoreBrand500 else StoreSlate600,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = StoreSlate200)

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Kontrol Diskon Kasir",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = StoreSlate900,
                        )
                        Text(
                            text = "Diskon melebihi persentase ini otomatis meminta persetujuan (PIN/login) pemilik di kasir.",
                            fontSize = 12.sp,
                            color = StoreSlate500,
                        )
                    }
                    val discountLimitError = uiState.fieldErrors["cashierDiscountLimitPct"]
                    StoreInputField(
                        label = "Batas Diskon Kasir Tanpa Approval (%)",
                        value = uiState.cashierDiscountLimitInput,
                        onValueChange = onCashierDiscountLimitChanged,
                        placeholder = "10",
                        leadingIcon = Icons.AutoMirrored.Outlined.ReceiptLong,
                        isError = discountLimitError != null,
                        supportingText = discountLimitError ?: "Nilai 0 - 100 (default 10%). Isi 0 jika semua diskon wajib approval.",
                    )
                }

                SecurityPolicyFieldsSection(
                    offlinePinValidDaysInput = uiState.offlinePinValidDaysInput,
                    managerApprovalTtlInput = uiState.managerApprovalTtlInput,
                    onOfflinePinValidDaysChanged = onOfflinePinValidDaysChanged,
                    onManagerApprovalTtlChanged = onManagerApprovalTtlChanged,
                )

                Button(
                    onClick = {
                        if (uiState.hasTaxChanges) {
                            showTaxConfirmDialog = true
                        } else {
                            onSave()
                        }
                    },
                    enabled = !uiState.isSaving,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StoreBrand500,
                        contentColor = Color.White,
                        disabledContainerColor = StoreSlate200,
                        disabledContentColor = StoreSlate400,
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("settings-store-save"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (uiState.isSaving) "Menyimpan..." else "Simpan Perubahan",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White,
                    )
                }
            }
        }

        if (documentSettingsActions != null) {
            DocumentSettingsCard(
                uiState = documentSettingsActions.state,
                onRetry = documentSettingsActions.onRetry,
                onInvoiceFooterChanged = documentSettingsActions.onInvoiceFooterChanged,
                onAddTerm = documentSettingsActions.onAddTerm,
                onUpdateTerm = documentSettingsActions.onUpdateTerm,
                onRemoveTerm = documentSettingsActions.onRemoveTerm,
                onAddFleet = documentSettingsActions.onAddFleet,
                onUpdateFleet = documentSettingsActions.onUpdateFleet,
                onRemoveFleet = documentSettingsActions.onRemoveFleet,
                onAddInstruction = documentSettingsActions.onAddInstruction,
                onUpdateInstruction = documentSettingsActions.onUpdateInstruction,
                onRemoveInstruction = documentSettingsActions.onRemoveInstruction,
                onSave = documentSettingsActions.onSave,
            )
        }
    }

    if (showTaxConfirmDialog) {
        TaxSettingsConfirmDialog(
            onDismiss = { showTaxConfirmDialog = false },
            onConfirm = {
                showTaxConfirmDialog = false
                onSave()
            },
        )
    }
}

@Composable
internal fun StoreInputField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    leadingIcon: ImageVector,
    modifier: Modifier = Modifier,
    minLines: Int = 1,
    isError: Boolean = false,
    supportingText: String? = null,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (isError) Color(0xFFDC2626) else StoreSlate900,
        )

        TextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = {
                Text(
                    text = placeholder,
                    fontSize = 14.sp,
                    color = StoreSlate400,
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = if (isError) Color(0xFFDC2626) else StoreSlate400,
                    modifier = Modifier.size(18.dp),
                )
            },
            isError = isError,
            supportingText = supportingText?.let { text ->
                {
                    Text(
                        text = text,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (isError) Color(0xFFDC2626) else StoreSlate500,
                    )
                }
            },
            minLines = minLines,
            singleLine = minLines == 1,
            shape = RoundedCornerShape(12.dp),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = if (isError) Color(0xFFFFF5F5) else Color.White,
                unfocusedContainerColor = if (isError) Color(0xFFFFF5F5) else Color(0xFFF8FAF9),
                disabledContainerColor = Color(0xFFF8FAF9),
                errorContainerColor = Color(0xFFFFF5F5),
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent,
                errorIndicatorColor = Color.Transparent,
                focusedTextColor = StoreSlate900,
                unfocusedTextColor = StoreSlate900,
                errorTextColor = StoreSlate900,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    1.dp,
                    if (isError) Color(0xFFEF4444) else StoreSlate200,
                    RoundedCornerShape(12.dp),
                ),
        )
    }
}
