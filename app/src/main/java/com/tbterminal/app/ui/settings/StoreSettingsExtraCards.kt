package com.tbterminal.app.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tbterminal.app.ui.components.AppAlertDialog
import com.tbterminal.app.ui.theme.Muted
import com.tbterminal.app.ui.theme.TbAmber
import com.tbterminal.app.ui.theme.TbOutline
import com.tbterminal.app.ui.theme.TbText
import com.tbterminal.app.ui.theme.TbTextMuted

@Composable
internal fun BusinessProfileAndTimezoneReadOnlyCard(
    tenantName: String,
    outletCode: String,
    timezone: String,
    modifier: Modifier = Modifier,
) {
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
            Text(
                text = "Profil Usaha & Zona Waktu",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = TbText,
            )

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

            Column {
                Text(text = "Zona Waktu", fontSize = 11.sp, color = TbTextMuted)
                Text(
                    text = timezone.ifBlank { "Asia/Jakarta" },
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = TbText,
                )
            }

            Text(
                text = "Identitas usaha utama dan zona waktu bersifat hanya-baca di aplikasi.",
                fontSize = 11.sp,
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
