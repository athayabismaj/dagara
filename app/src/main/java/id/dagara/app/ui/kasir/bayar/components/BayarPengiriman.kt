package id.dagara.app.ui.kasir.bayar.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.kasir.bayar.PengirimanActions
import id.dagara.app.ui.kasir.shared.KasirFieldNote
import id.dagara.app.ui.kasir.shared.KasirTextField
import id.dagara.app.ui.theme.DagaraColorTokens

/** Isian surat jalan. Ongkos kirim hanya dicatat; tidak pernah masuk ke total tagihan. */
@Composable
internal fun BayarPengiriman(
    state: CheckoutUiState,
    fleetOptions: List<String>,
    enabled: Boolean,
    actions: PengirimanActions,
    colors: DagaraColorTokens,
) {
    DeliverySwitch(state.isDeliveryEnabled, enabled, actions.onToggle, colors)
    if (!state.isDeliveryEnabled) return
    // Armada pilihan sebelum daftarnya diubah pemilik tetap tampil.
    val fleets = (listOfNotNull(state.deliveryFleet.takeIf { it.isNotBlank() && it !in fleetOptions }) + fleetOptions)
    if (fleets.isNotEmpty()) {
        BayarField("Armada", colors) {
            BayarRadioList(fleets.map { BayarOption(it, it) }, state.deliveryFleet, actions.onFleetChosen, "bayar-armada", enabled, colors)
        }
    }
    DeliveryText("Alamat kirim", state.deliveryAddress, actions.onAddressChanged, "Alamat lengkap dan patokan", "bayar-kirim-alamat", enabled, colors, minLines = 2)
    DeliveryText(
        "Nomor HP penerima", state.deliveryRecipientPhone, actions.onPhoneChanged, "08xx-xxxx-xxxx", "bayar-kirim-hp", enabled, colors,
        keyboard = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Next),
    )
    DeliveryText("Nama sopir", state.deliveryCourier, actions.onDriverChanged, "Nama sopir", "bayar-kirim-sopir", enabled, colors)
    DeliveryText(
        "Nomor polisi", state.deliveryVehiclePlate, actions.onPlateChanged, "B 1234 XX", "bayar-kirim-nopol", enabled, colors,
        keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Next),
    )
    BayarField("Ongkos kirim", colors) {
        RupiahField(state.deliveryFeeInput, actions.onFeeChanged, "Ongkos kirim", "bayar-kirim-ongkos", enabled, colors)
        KasirFieldNote("Dicatat di surat jalan, tidak menambah total.", "bayar-kirim-ongkos-keterangan", colors)
    }
    DeliveryText(
        "Instruksi untuk sopir (opsional)", state.deliverySpecialInstructions, actions.onInstructionsChanged,
        "Contoh: hubungi sebelum tiba", "bayar-kirim-instruksi", enabled, colors,
        keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
    )
}

@Composable
private fun DeliverySwitch(checked: Boolean, enabled: Boolean, onToggle: (Boolean) -> Unit, colors: DagaraColorTokens) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onToggle)
            .testTag("bayar-kirim"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "Kirim dengan armada",
                style = berandaTextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, color = colors.teks),
            )
            Text(
                if (checked) "Surat jalan dibuat setelah pembayaran" else "Barang dibawa sendiri oleh pembeli",
                style = berandaTextStyle(fontSize = 13.sp, lineHeight = 18.sp, color = colors.teksKedua),
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.teksTombolHijau,
                checkedTrackColor = colors.tombolHijau,
                checkedBorderColor = colors.tombolHijau,
                uncheckedThumbColor = colors.permukaan,
                uncheckedTrackColor = colors.garisKolom,
                uncheckedBorderColor = colors.garisKolom,
            ),
        )
    }
}

@Composable
private fun DeliveryText(
    title: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    testTag: String,
    enabled: Boolean,
    colors: DagaraColorTokens,
    minLines: Int = 1,
    keyboard: KeyboardOptions = KeyboardOptions(
        capitalization = KeyboardCapitalization.Words,
        imeAction = if (minLines == 1) ImeAction.Next else ImeAction.Default,
    ),
) {
    BayarField(title, colors) {
        KasirTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = placeholder,
            testTag = testTag,
            colors = colors,
            label = title,
            minLines = minLines,
            enabled = enabled,
            keyboardOptions = keyboard,
            isFilled = true,
        )
    }
}
