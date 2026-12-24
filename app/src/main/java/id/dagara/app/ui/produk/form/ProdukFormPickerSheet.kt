package id.dagara.app.ui.produk.form

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.produk.ProdukIcons
import id.dagara.app.ui.produk.produkTextStyle
import id.dagara.app.ui.produk.shared.ProdukFieldStyle
import id.dagara.app.ui.produk.shared.ProdukFormField
import id.dagara.app.ui.settings.ProfileModalSheetOrDialog
import id.dagara.app.ui.theme.DagaraColorTokens

/** Kolom cari baru berguna bila daftarnya tidak muat satu layar. */
private const val SEARCH_FROM = 9

/** Memilih kategori atau satuan; daftar kosong langsung menawarkan menambah yang baru. */
@Composable
internal fun OptionPickerSheet(
    kind: PickerKind,
    options: OptionList,
    selectedId: String?,
    /** Satuan kedua tidak boleh sama dengan satuan dasar. */
    hiddenId: String?,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    onSelect: (FormOption) -> Unit,
    onAdd: () -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) = ProfileModalSheetOrDialog(
    isTablet = isTablet,
    dismissEnabled = true,
    colors = colors,
    onDismiss = onDismiss,
    testTag = "produk-form-pilihan",
) {
    var query by remember(kind) { mutableStateOf("") }
    val available = options.items.filter { it.id != hiddenId }
    val shown = query.trim().let { text ->
        available.filter { it.name.contains(text, ignoreCase = true) || it.symbol.contains(text, ignoreCase = true) }
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = kind.title,
            style = produkTextStyle(18.sp, 26.sp, FontWeight.Bold, colors.teks),
            modifier = Modifier.padding(bottom = 12.dp).semantics { heading() },
        )
        if (available.size >= SEARCH_FROM) {
            ProdukFormField(
                label = "Cari",
                value = query,
                onValueChange = { query = it.take(50) },
                colors = colors,
                testTag = "produk-form-pilihan-cari",
                modifier = Modifier.padding(bottom = 8.dp),
                style = ProdukFieldStyle(placeholder = "Cari ${kind.tab.one}", keyboardType = KeyboardType.Text),
            )
        }
        when {
            options.isLoading && available.isEmpty() -> Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) {
                CircularProgressIndicator(color = colors.teksKedua, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
            }
            options.error != null && available.isEmpty() -> {
                Message("Daftar ${kind.tab.one} gagal dimuat. ${options.error}", colors)
                PrimarySheetButton("Coba lagi", enabled = true, colors, onRetry, testTag = "produk-form-pilihan-coba-lagi")
            }
            available.isEmpty() -> {
                Message("Belum ada ${kind.tab.one}. Tambahkan yang pertama.", colors)
                PrimarySheetButton("Tambah baru", enabled = true, colors, onAdd, testTag = "produk-form-pilihan-tambah")
            }
            else -> {
                shown.forEach { option -> OptionRow(option, option.id == selectedId, colors) { onSelect(option) } }
                if (shown.isEmpty()) Message("Tidak ada ${kind.tab.one} yang cocok.", colors)
                AddRow(kind, colors, onAdd)
            }
        }
    }
}

@Composable
private fun Message(text: String, colors: DagaraColorTokens) = Text(
    text = text,
    style = produkTextStyle(14.sp, 20.sp, color = colors.teksKedua),
    modifier = Modifier.padding(vertical = 12.dp),
)

@Composable
private fun OptionRow(option: FormOption, isSelected: Boolean, colors: DagaraColorTokens, onClick: () -> Unit) = Row(
    modifier = Modifier
        .fillMaxWidth()
        .clickable(role = Role.Button, onClick = onClick)
        .semantics { selected = isSelected }
        .heightIn(min = 48.dp)
        .testTag("produk-form-pilihan-${option.id}"),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
) {
    Text(
        text = option.name,
        style = produkTextStyle(15.sp, 22.sp, if (isSelected) FontWeight.Bold else FontWeight.Medium, colors.teks),
        modifier = Modifier.weight(1f),
    )
    if (option.symbol.isNotBlank()) Text(option.symbol, style = produkTextStyle(13.sp, 18.sp, color = colors.teksKedua))
    if (isSelected) Icon(KeuanganIcons.Check, contentDescription = null, tint = colors.teks, modifier = Modifier.size(18.dp))
}

@Composable
private fun AddRow(kind: PickerKind, colors: DagaraColorTokens, onClick: () -> Unit) = Row(
    modifier = Modifier
        .fillMaxWidth()
        .clickable(role = Role.Button, onClick = onClick)
        .heightIn(min = 52.dp)
        .testTag("produk-form-pilihan-tambah"),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
) {
    Icon(ProdukIcons.Plus, contentDescription = null, tint = colors.teks, modifier = Modifier.size(18.dp))
    Text("Tambah ${kind.tab.one} baru", style = produkTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks))
}
