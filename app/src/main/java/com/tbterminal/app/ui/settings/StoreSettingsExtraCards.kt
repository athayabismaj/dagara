package com.tbterminal.app.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tbterminal.app.ui.components.AppAlertDialog
import com.tbterminal.app.ui.theme.Brand
import com.tbterminal.app.ui.theme.Muted
import com.tbterminal.app.ui.theme.TbAmber
import com.tbterminal.app.ui.theme.TbError
import com.tbterminal.app.ui.theme.TbOutline
import com.tbterminal.app.ui.theme.TbText
import com.tbterminal.app.ui.theme.TbTextMuted

@Composable
internal fun BusinessProfileAndTimezoneReadOnlyCard(
    tenantName: String,
    outletCode: String,
    timezone: String,
    modifier: Modifier = Modifier,
    tenantCode: String = "",
    isUpdatingTenantName: Boolean = false,
    onUpdateTenantName: ((String) -> Unit)? = null,
) {
    var showEditDialog by remember { mutableStateOf(false) }
    var pendingConfirmName by remember { mutableStateOf<String?>(null) }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("settings-business-profile-readonly-card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, TbOutline),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Profil Usaha & Zona Waktu",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = TbText,
                )
                if (onUpdateTenantName != null) {
                    TextButton(
                        onClick = { showEditDialog = true },
                        enabled = !isUpdatingTenantName,
                        modifier = Modifier.testTag("settings-edit-tenant-name-btn"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = null,
                            tint = Brand,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (isUpdatingTenantName) "Menyimpan..." else "Ubah nama",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Brand,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "Nama Usaha", fontSize = 11.sp, color = TbTextMuted)
                    Text(
                        text = tenantName.ifBlank { "Belum tersedia" },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TbText,
                        modifier = Modifier.testTag("settings-tenant-name-value"),
                    )
                }
                if (tenantCode.isNotBlank()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = "Kode Usaha", fontSize = 11.sp, color = TbTextMuted)
                        Text(
                            text = tenantCode,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = TbText,
                            modifier = Modifier.testTag("settings-tenant-code-value"),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "Zona Waktu", fontSize = 11.sp, color = TbTextMuted)
                    Text(
                        text = timezone.ifBlank { "Asia/Jakarta" },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = TbText,
                    )
                }
                if (outletCode.isNotBlank()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = "Kode Outlet", fontSize = 11.sp, color = TbTextMuted)
                        Text(
                            text = outletCode,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = TbText,
                        )
                    }
                }
            }

            Text(
                text = "Kode usaha, kode outlet, dan zona waktu bersifat hanya-baca dan tidak dapat diubah.",
                fontSize = 11.sp,
                color = Muted,
            )
        }
    }

    if (showEditDialog && onUpdateTenantName != null) {
        var nameInput by remember(tenantName) { mutableStateOf(tenantName) }
        var errorText by remember { mutableStateOf<String?>(null) }

        AppAlertDialog(
            title = "Ubah nama usaha",
            onDismiss = { showEditDialog = false },
            confirmText = "Lanjut",
            onConfirm = {
                val clean = nameInput.trim()
                when {
                    clean.isEmpty() -> errorText = "Nama usaha tidak boleh kosong."
                    clean.length > 150 -> errorText = "Nama usaha maksimal 150 karakter."
                    else -> {
                        showEditDialog = false
                        pendingConfirmName = clean
                    }
                }
            },
            dismissText = "Batal",
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Kode usaha ($tenantCode) dan zona waktu (${timezone.ifBlank { "Asia/Jakarta" }}) tidak akan berubah.",
                    fontSize = 12.sp,
                    color = Muted,
                )
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = {
                        nameInput = it.take(150)
                        errorText = null
                    },
                    label = { Text("Nama usaha") },
                    singleLine = true,
                    isError = errorText != null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings-tenant-name-input"),
                )
                if (errorText != null) {
                    Text(text = errorText.orEmpty(), fontSize = 12.sp, color = TbError)
                }
            }
        }
    }

    pendingConfirmName?.let { confirmed ->
        AppAlertDialog(
            title = "Simpan perubahan nama usaha?",
            onDismiss = { pendingConfirmName = null },
            confirmText = "Simpan",
            onConfirm = {
                pendingConfirmName = null
                onUpdateTenantName?.invoke(confirmed)
            },
            dismissText = "Batal",
            confirmContainerColor = TbAmber,
        ) {
            Text(
                text = "Nama usaha akan diubah menjadi \"$confirmed\" dan diperbarui di seluruh perangkat.",
                fontSize = 13.sp,
                color = Muted,
            )
        }
    }
}

@Composable
internal fun SecurityPolicyFieldsSection(
    offlinePinValidDaysInput: String,
    managerApprovalTtlInput: String,
    onOfflinePinValidDaysChanged: (String) -> Unit,
    onManagerApprovalTtlChanged: (String) -> Unit,
) {
    HorizontalDivider(color = TbOutline)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "Kebijakan PIN Offline & Persetujuan Manajer",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = TbText,
            )
            Text(
                text = "Atur masa berlaku verifikasi PIN offline (hari) dan masa berlaku kode persetujuan manajer (menit).",
                fontSize = 12.sp,
                color = TbTextMuted,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = offlinePinValidDaysInput,
                onValueChange = onOfflinePinValidDaysChanged,
                label = { Text("Masa berlaku PIN offline (hari)", fontSize = 12.sp) },
                placeholder = { Text("7") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings-offline-pin-valid-days"),
            )
            OutlinedTextField(
                value = managerApprovalTtlInput,
                onValueChange = onManagerApprovalTtlChanged,
                label = { Text("TTL approval manajer (menit)", fontSize = 12.sp) },
                placeholder = { Text("15") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings-manager-approval-ttl"),
            )
        }
    }
}

@Composable
internal fun TaxSettingsConfirmDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AppAlertDialog(
        title = "Simpan perubahan pajak?",
        onDismiss = onDismiss,
        confirmText = "Simpan",
        onConfirm = onConfirm,
        dismissText = "Batal",
        confirmContainerColor = TbAmber,
    ) {
        Text(
            text = "Perubahan status, tarif, atau mode pajak akan memengaruhi perhitungan transaksi kasir dan tampilan struk.",
            fontSize = 13.sp,
            color = Muted,
        )
    }
}
