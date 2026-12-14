package id.dagara.app.ui.checkout.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.components.AppSheetFooter
import id.dagara.app.ui.components.AppSheetModal
import id.dagara.app.ui.dashboard.owner.OWNER_FILTER_MAX_PHONE_HEIGHT_FRACTION
import id.dagara.app.ui.dashboard.owner.ownerTextStyle
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.ChipBg
import id.dagara.app.ui.theme.FieldErrorColor
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.OwnerBorder
import id.dagara.app.ui.theme.SurfaceWhite

@Composable
fun QuickAddCustomerSheet(
    initialName: String = "",
    isSubmitting: Boolean = false,
    errorMessage: String? = null,
    onDismiss: () -> Unit,
    onSubmit: (name: String, phone: String, address: String, isContractor: Boolean) -> Unit
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    var phone by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var isContractor by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    AppSheetModal(
        title = "Tambah pelanggan baru",
        subtitle = "Daftarkan pelanggan cepat untuk nota & riwayat",
        onDismiss = { if (!isSubmitting) onDismiss() },
        dismissOnClickOutside = !isSubmitting,
        maxPhoneHeightFraction = OWNER_FILTER_MAX_PHONE_HEIGHT_FRACTION,
        footer = { isTablet ->
            AppSheetFooter(
                isTablet = isTablet,
                primaryText = if (isSubmitting) "Menyimpan..." else "Simpan & pilih",
                onPrimaryClick = {
                    if (name.trim().isBlank()) {
                        validationError = "Nama pelanggan wajib diisi."
                    } else {
                        onSubmit(name.trim(), phone.trim(), address.trim(), isContractor)
                    }
                },
                secondaryText = "Batal",
                onSecondaryClick = onDismiss,
                primaryEnabled = !isSubmitting,
                secondaryEnabled = !isSubmitting,
                isLoading = isSubmitting
            )
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            val displayError = validationError ?: errorMessage
            if (!displayError.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(FieldErrorColor.copy(alpha = 0.08f))
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = displayError,
                        style = ownerTextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, color = FieldErrorColor)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Nama lengkap pelanggan *",
                    style = ownerTextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        validationError = null
                    },
                    placeholder = { Text("Contoh: Pak Haji Bambang", style = ownerTextStyle(fontSize = 13.sp, lineHeight = 18.sp, color = Muted)) },
                    leadingIcon = {
                        Icon(Icons.Outlined.Person, contentDescription = null, tint = Muted, modifier = Modifier.size(20.dp))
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
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next)
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "No. telepon / WhatsApp",
                    style = ownerTextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    placeholder = { Text("Contoh: 081234567890", style = ownerTextStyle(fontSize = 13.sp, lineHeight = 18.sp, color = Muted)) },
                    leadingIcon = {
                        Icon(Icons.Outlined.Phone, contentDescription = null, tint = Muted, modifier = Modifier.size(20.dp))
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
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Next)
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Alamat / catatan lokasi (opsional)",
                    style = ownerTextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    placeholder = { Text("Contoh: Proyek Ruko Jl. Sudirman No. 12", style = ownerTextStyle(fontSize = 13.sp, lineHeight = 18.sp, color = Muted)) },
                    leadingIcon = {
                        Icon(Icons.Outlined.LocationOn, contentDescription = null, tint = Muted, modifier = Modifier.size(20.dp))
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    maxLines = 2,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Brand,
                        unfocusedBorderColor = OwnerBorder,
                        focusedContainerColor = SurfaceWhite,
                        unfocusedContainerColor = ChipBg
                    )
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(ChipBg)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        Icons.Outlined.Business,
                        contentDescription = null,
                        tint = Brand,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = "Pelanggan proyek / kontraktor",
                            style = ownerTextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                        )
                        Text(
                            text = "Tandai untuk harga khusus atau proyek",
                            style = ownerTextStyle(fontSize = 11.5.sp, lineHeight = 16.sp, color = Muted)
                        )
                    }
                }
                Switch(
                    checked = isContractor,
                    onCheckedChange = { isContractor = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = OnBrand,
                        checkedTrackColor = Brand
                    )
                )
            }
        }
    }
}

