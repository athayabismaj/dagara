package id.dagara.app.ui.kasir.shared

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.repository.ApproverOption
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.kasir.keranjang.PersetujuanPemilikUiState
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.theme.DagaraColorTokens

@Composable
internal fun OwnerPin(
    state: PersetujuanPemilikUiState,
    onSelectOwner: (String) -> Unit,
    onPinChanged: (String) -> Unit,
    colors: DagaraColorTokens,
    /** `null`: tombol selesai di keyboard hanya menutup keyboard, karena masih ada yang perlu dibaca sebelum mengirim. */
    onSubmit: (() -> Unit)? = null,
    enabled: Boolean = true,
) {
    val owners = state.owners
    if (owners == null) {
        Box(modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("persetujuan-memuat"), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = colors.hijau, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
        }
        return
    }
    if (owners.size > 1) OwnerChoices(owners, state.ownerId, onSelectOwner, colors, enabled)
    val owner = owners.firstOrNull { it.membershipId == state.ownerId } ?: return
    val label = "PIN ${owner.name} (pemilik)"
    val focus = remember { FocusRequester() }
    LaunchedEffect(owner.membershipId) { if (onSubmit != null) runCatching { focus.requestFocus() } }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = berandaTextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, color = colors.teksKedua))
        KasirTextField(
            value = state.pin,
            onValueChange = onPinChanged,
            placeholder = "4 sampai 6 angka",
            label = label,
            testTag = "persetujuan-pin",
            colors = colors,
            enabled = enabled && !state.isSubmitting && state.lockedSeconds == 0L,
            isError = state.error != null || state.lockedSeconds > 0,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
            keyboardActions = if (onSubmit == null) KeyboardActions.Default else KeyboardActions(onDone = { onSubmit() }),
            modifier = Modifier.focusRequester(focus),
        )
        if (state.lockedSeconds > 0) {
            KasirFieldNote("Terlalu banyak percobaan. Coba lagi dalam ${countdownText(state.lockedSeconds)}.", "persetujuan-salah", colors, isError = true)
        } else {
            state.error?.let { KasirFieldNote(it, "persetujuan-salah", colors, isError = true, scrollsIntoView = true) }
        }
    }
}

/** Hanya nama; email dan nomor HP pemilik tidak pernah ditampilkan ke kasir. */
@Composable
private fun OwnerChoices(owners: List<ApproverOption>, selectedId: String?, onSelect: (String) -> Unit, colors: DagaraColorTokens, enabled: Boolean) {
    Text("Pilih pemilik", style = berandaTextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, color = colors.teksKedua))
    Column(modifier = Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        owners.forEach { owner ->
            val isSelected = owner.membershipId == selectedId
            val shape = RoundedCornerShape(10.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(shape)
                    .border(if (isSelected) 2.dp else 1.dp, if (isSelected) colors.fokus else colors.garis, shape)
                    .selectable(selected = isSelected, enabled = enabled, role = Role.RadioButton) { onSelect(owner.membershipId) }
                    .padding(horizontal = 14.dp)
                    .testTag("persetujuan-pemilik-${owner.membershipId}"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    owner.name,
                    modifier = Modifier.weight(1f),
                    style = berandaTextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, color = colors.teks),
                )
                if (isSelected) Icon(KeuanganIcons.Check, contentDescription = null, tint = colors.tautan, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
internal fun ApprovalNotice(title: String, message: String, colors: DagaraColorTokens) {
    Column(modifier = Modifier.fillMaxWidth().testTag("persetujuan-kabar")) {
        Text(title, style = berandaTextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, color = colors.teks))
        Text(message, style = berandaTextStyle(fontSize = 13.sp, lineHeight = 20.sp, color = colors.teksKedua))
    }
}

/** 299 detik menjadi "4:59". */
internal fun countdownText(seconds: Long): String = "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
