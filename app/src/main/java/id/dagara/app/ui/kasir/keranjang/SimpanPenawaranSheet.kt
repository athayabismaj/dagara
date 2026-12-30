package id.dagara.app.ui.kasir.keranjang

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.kasir.keranjang.components.KeranjangCustomerCard
import id.dagara.app.ui.kasir.shared.KasirFieldNote
import id.dagara.app.ui.kasir.shared.KasirOutlineButton
import id.dagara.app.ui.kasir.shared.KasirSheet
import id.dagara.app.ui.kasir.shared.KasirTextField
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.rememberDagaraColors

/** Simpan isi keranjang sebagai penawaran (RAB). Stok dan keranjangnya tidak berubah. */
@Composable
internal fun SimpanPenawaranSheet(
    state: CheckoutUiState,
    onNameChanged: (String) -> Unit,
    onValidDaysChanged: (String) -> Unit,
    onNotesChanged: (String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
    /** Membuka daftar penawaran untuk memeriksa kiriman yang belum pasti. */
    onOpenList: () -> Unit,
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    val isSaving = state.isSavingQuotation
    val customer = state.selectedCustomer
    KasirSheet(
        title = "Simpan penawaran",
        testTag = "penawaran",
        onDismiss = { if (!isSaving) onDismiss() },
        colors = colors,
        footer = {
            val canSave = !isSaving && (customer != null || state.quotationNameInput.isNotBlank())
            if (state.isQuotationSaveUncertain && !isSaving) {
                KasirOutlineButton("Simpan lagi", onSave, "penawaran-simpan-lagi", colors, Modifier.weight(1f), enabled = canSave)
                PrimarySheetButton("Periksa daftar", enabled = true, colors, onOpenList, "penawaran-periksa", modifier = Modifier.weight(1f))
                return@KasirSheet
            }
            PrimarySheetButton(
                label = if (isSaving) "Menyimpan…" else "Simpan penawaran",
                enabled = canSave,
                colors = colors,
                onClick = onSave,
                testTag = "penawaran-simpan",
                modifier = Modifier.weight(1f),
            )
        },
    ) {
        CartSummaryCard(state, colors)
        if (customer != null) {
            KeranjangCustomerCard(customer, onClick = null, colors = colors)
        } else {
            KasirTextField(
                value = state.quotationNameInput,
                onValueChange = onNameChanged,
                placeholder = "Nama pelanggan atau proyek",
                testTag = "penawaran-nama",
                colors = colors,
                enabled = !isSaving,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
            )
        }
        KasirTextField(
            value = state.quotationValidDaysInput,
            onValueChange = onValidDaysChanged,
            placeholder = "14",
            label = "Masa berlaku dalam hari",
            testTag = "penawaran-hari",
            colors = colors,
            enabled = !isSaving,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
            leading = { FieldHint("Berlaku", colors) },
            trailing = { FieldHint("hari", colors, Modifier.padding(end = 10.dp)) },
        )
        KasirTextField(
            value = state.quotationNotesInput,
            onValueChange = onNotesChanged,
            placeholder = "Catatan (opsional)",
            testTag = "penawaran-catatan",
            colors = colors,
            enabled = !isSaving,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        )
        state.quotationError?.let { KasirFieldNote(it, "penawaran-galat", colors, isError = true) }
        if (state.isQuotationSaveUncertain && !isSaving) {
            KasirFieldNote(
                "Belum ada jawaban dari Dagara, jadi penawaran ini belum pasti tersimpan. Aplikasi tidak mengirimnya ulang. " +
                    "Periksa daftar penawaran dulu; simpan lagi hanya bila belum ada di sana.",
                "penawaran-belum-pasti",
                colors,
                isError = true,
                scrollsIntoView = true,
            )
        }
        KasirFieldNote("Stok tidak berkurang dan isi keranjang tidak berubah.", "penawaran-keterangan", colors)
    }
}

@Composable
private fun FieldHint(text: String, colors: DagaraColorTokens, modifier: Modifier = Modifier) {
    Text(text, style = berandaTextStyle(fontSize = 15.sp, lineHeight = 22.sp, color = colors.teksKedua), modifier = modifier)
}
