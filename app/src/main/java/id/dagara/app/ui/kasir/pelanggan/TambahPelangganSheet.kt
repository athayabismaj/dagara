package id.dagara.app.ui.kasir.pelanggan

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import id.dagara.app.data.validation.limitChars
import id.dagara.app.ui.kasir.shared.KasirFieldNote
import id.dagara.app.ui.kasir.shared.KasirSheet
import id.dagara.app.ui.kasir.shared.KasirTextField
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.rememberDagaraColors

private const val NAME_LIMIT = 80
private const val PHONE_LIMIT = 20
private const val ADDRESS_LIMIT = 200

/** Kata yang sudah diketik di kolom cari: angka berarti telepon, selain itu nama. */
internal fun isPhoneQuery(query: String): Boolean {
    val text = query.trim()
    return text.any(Char::isDigit) && text.all { it.isDigit() || it in "+-() " }
}

/** Pelanggan baru; tetap bisa disimpan saat offline. */
@Composable
internal fun TambahPelangganSheet(
    initialQuery: String,
    isSaving: Boolean,
    error: String?,
    onSave: (name: String, phone: String, address: String) -> Unit,
    onDismiss: () -> Unit,
    saveLabel: String = "Simpan dan pilih",
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    val isPhone = isPhoneQuery(initialQuery)
    var name by rememberSaveable { mutableStateOf(if (isPhone) "" else initialQuery.trim().limitChars(NAME_LIMIT)) }
    var phone by rememberSaveable { mutableStateOf(if (isPhone) initialQuery.trim().take(PHONE_LIMIT) else "") }
    var address by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val canSave = name.isNotBlank() && !isSaving
    fun save() {
        if (canSave) onSave(name, phone, address)
    }
    KasirSheet(
        title = "Tambah pelanggan",
        testTag = "pelanggan-baru",
        onDismiss = { if (!isSaving) onDismiss() },
        colors = colors,
        footer = {
            PrimarySheetButton(if (isSaving) "Menyimpan…" else saveLabel, canSave, colors, ::save, "pelanggan-baru-simpan", modifier = Modifier.weight(1f))
        },
    ) {
        KasirTextField(
            value = name,
            onValueChange = { name = it.limitChars(NAME_LIMIT) },
            placeholder = "Nama pelanggan",
            title = "Nama",
            testTag = "pelanggan-baru-nama",
            colors = colors,
            enabled = !isSaving,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
            modifier = Modifier.focusRequester(focus),
        )
        KasirTextField(
            value = phone,
            onValueChange = { typed -> phone = typed.filter { it.isDigit() || it in "+-() " }.take(PHONE_LIMIT) },
            placeholder = "08xx-xxxx-xxxx",
            label = "Telepon",
            title = "Telepon (opsional)",
            testTag = "pelanggan-baru-telepon",
            colors = colors,
            enabled = !isSaving,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Next),
        )
        KasirTextField(
            value = address,
            onValueChange = { address = it.replace('\n', ' ').limitChars(ADDRESS_LIMIT) },
            placeholder = "Alamat pelanggan",
            title = "Alamat (opsional)",
            minLines = 2,
            testTag = "pelanggan-baru-alamat",
            colors = colors,
            enabled = !isSaving,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { save() }),
        )
        error?.let { KasirFieldNote(it, "pelanggan-baru-galat", colors, isError = true) }
        KasirFieldNote("Disimpan sebagai pelanggan biasa. Kontraktor hanya bisa ditambahkan pemilik.", "pelanggan-baru-keterangan", colors)
    }
}

@Preview(widthDp = 390, heightDp = 700)
@Composable
private fun TambahPelangganPreview() {
    DagaraTheme { TambahPelangganSheet("Bu Ratna", isSaving = false, error = null, onSave = { _, _, _ -> }, onDismiss = {}) }
}
