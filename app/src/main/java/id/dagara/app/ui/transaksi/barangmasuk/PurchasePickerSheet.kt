package id.dagara.app.ui.transaksi.barangmasuk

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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.OutletSummary
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.produk.ProdukIcons
import id.dagara.app.ui.produk.produkTextStyle
import id.dagara.app.ui.produk.shared.ProdukFieldStyle
import id.dagara.app.ui.produk.shared.ProdukFormField
import id.dagara.app.ui.settings.ProfileModalSheetOrDialog
import id.dagara.app.ui.theme.DagaraColorTokens

internal data class PurchasePickerActions(
    val onOpen: (PurchasePicker) -> Unit = {},
    val onClose: () -> Unit = {},
    val onQuery: (String) -> Unit = {},
    /** Enter di kolom cari atau kode dari alat pemindai. */
    val onSubmit: (String) -> Unit = {},
    val onRetry: () -> Unit = {},
    val onLoadMore: () -> Unit = {},
    val onPickProduct: (FormProduct) -> Unit = {},
    val onPickSupplier: (FormSupplier) -> Unit = {},
    /** `null` bila pengguna tidak berhak menambahnya. */
    val onAddProduct: (() -> Unit)? = null,
    val onAddSupplier: (() -> Unit)? = null,
)

/** Memilih produk atau supplier; pencariannya dikerjakan server. */
@Composable
internal fun PurchasePickerSheet(
    state: PurchasePickerState,
    addedProductIds: Set<String>,
    actions: PurchasePickerActions,
    isTablet: Boolean,
    colors: DagaraColorTokens,
) = ProfileModalSheetOrDialog(
    isTablet = isTablet,
    dismissEnabled = true,
    colors = colors,
    onDismiss = actions.onClose,
    testTag = "barang-masuk-pilihan",
) {
    val isSupplier = state.open == PurchasePicker.SUPPLIER
    val what = if (isSupplier) "supplier" else "produk"
    val searchFocus = remember { FocusRequester() }
    // Kolom cari langsung aktif supaya pindaian berikutnya masuk ke sini.
    LaunchedEffect(Unit) { runCatching { searchFocus.requestFocus() } }
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "Pilih $what",
            style = produkTextStyle(18.sp, 26.sp, FontWeight.Bold, colors.teks),
            modifier = Modifier.padding(bottom = 12.dp).semantics { heading() },
        )
        ProdukFormField(
            label = if (isSupplier) "Cari nama supplier" else "Cari nama, SKU, atau pindai barcode",
            value = state.query,
            onValueChange = { actions.onQuery(it.take(MAX_QUERY_LENGTH)) },
            colors = colors,
            testTag = "barang-masuk-pilihan-cari",
            modifier = Modifier.padding(bottom = 8.dp),
            style = ProdukFieldStyle(placeholder = "Cari $what", keyboardType = KeyboardType.Text),
            inputModifier = Modifier.focusRequester(searchFocus).catchEnter { actions.onSubmit(state.query) },
            onDone = { actions.onSubmit(state.query) },
        )
        val onAdd = if (isSupplier) actions.onAddSupplier else actions.onAddProduct
        when {
            state.isLoading && state.isEmpty -> Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) {
                CircularProgressIndicator(color = colors.teksKedua, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
            }
            state.isFailed && state.isEmpty -> {
                Message("Daftar $what belum bisa dimuat. Periksa internet, lalu coba lagi.", colors)
                PrimarySheetButton("Coba lagi", enabled = true, colors, actions.onRetry, testTag = "barang-masuk-pilihan-coba-lagi")
            }
            state.isEmpty -> Message(emptyMessage(state, what), colors)
            isSupplier -> state.suppliers.forEach { supplier ->
                PickerRow(supplier.name, supplierNote(supplier), "", false, colors, supplier.id) { actions.onPickSupplier(supplier) }
            }
            else -> state.products.forEach { product ->
                val isAdded = product.id in addedProductIds
                PickerRow(
                    title = product.name,
                    note = productSummary(product, outletId = null),
                    trailing = if (isAdded) "Di nota" else "",
                    isSelected = isAdded,
                    colors = colors,
                    id = product.id,
                ) { actions.onPickProduct(product) }
            }
        }
        if (!state.isEmpty) MoreRow(state, actions, colors)
        if (onAdd != null) AddRow(if (isSupplier) "Supplier baru" else "Produk baru", colors, onAdd)
    }
}

private fun emptyMessage(state: PurchasePickerState, what: String): String = when {
    state.unknownCode != null ->
        "Kode ${state.unknownCode} tidak ditemukan di produk aktif. Cari namanya, atau tambahkan sebagai produk baru."
    state.query.isNotBlank() -> "Tidak ada $what yang cocok dengan \"${state.query.trim()}\"."
    else -> "Belum ada $what aktif."
}

private fun supplierNote(supplier: FormSupplier) = if (supplier.termDays > 0) "Tempo ${supplier.termDays} hari" else ""

@Composable
private fun MoreRow(state: PurchasePickerState, actions: PurchasePickerActions, colors: DagaraColorTokens) {
    if (state.isFailed) Message("Lanjutannya gagal dimuat. Periksa internet, lalu coba lagi.", colors)
    if (!state.hasMore) return
    TextButton(
        onClick = actions.onLoadMore,
        enabled = !state.isLoading && !state.isLoadingMore,
        modifier = Modifier.testTag("barang-masuk-pilihan-muat-lagi"),
    ) {
        val shown = maxOf(state.products.size, state.suppliers.size)
        Text(
            text = if (state.isLoadingMore) "Memuat…" else "Muat lagi ($shown dari ${state.total})",
            style = produkTextStyle(14.sp, 20.sp, FontWeight.SemiBold, colors.teks),
        )
    }
}

@Composable
private fun Message(text: String, colors: DagaraColorTokens) = Text(
    text = text,
    style = produkTextStyle(14.sp, 20.sp, color = colors.teksKedua),
    modifier = Modifier.padding(vertical = 12.dp).testTag("barang-masuk-pilihan-pesan"),
)

/** Satu baris pilihan; [id] ikut di tag pengujian. */
@Composable
internal fun PickerRow(
    title: String,
    note: String,
    trailing: String,
    isSelected: Boolean,
    colors: DagaraColorTokens,
    id: String,
    tagPrefix: String = "barang-masuk-pilihan",
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { selected = isSelected }
            .heightIn(min = 52.dp)
            .padding(vertical = 8.dp)
            .testTag("$tagPrefix-$id"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = produkTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks))
            if (note.isNotEmpty()) Text(note, style = produkTextStyle(13.sp, 18.sp, color = colors.teksKedua, tabularNumbers = true))
        }
        if (trailing.isNotEmpty()) Text(trailing, style = produkTextStyle(13.sp, 18.sp, FontWeight.Medium, colors.teksKedua))
        if (isSelected) Icon(KeuanganIcons.Check, contentDescription = null, tint = colors.teks, modifier = Modifier.size(18.dp))
    }
    HorizontalDivider(thickness = 1.dp, color = colors.garis)
}

@Composable
private fun AddRow(label: String, colors: DagaraColorTokens, onClick: () -> Unit) = Row(
    modifier = Modifier
        .fillMaxWidth()
        .clickable(role = Role.Button, onClick = onClick)
        .heightIn(min = 52.dp)
        .testTag("barang-masuk-pilihan-baru"),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
) {
    Icon(ProdukIcons.Plus, contentDescription = null, tint = colors.teks, modifier = Modifier.size(18.dp))
    Text(label, style = produkTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks))
}

@Composable
internal fun OutletPickerSheet(
    outlets: List<OutletSummary>,
    selectedId: String?,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    onDismiss: () -> Unit,
    title: String = "Pilih outlet tujuan",
    onSelect: (String) -> Unit,
) = ProfileModalSheetOrDialog(
    isTablet = isTablet,
    dismissEnabled = true,
    colors = colors,
    onDismiss = onDismiss,
    testTag = "barang-masuk-outlet-pilihan",
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = produkTextStyle(18.sp, 26.sp, FontWeight.Bold, colors.teks),
            modifier = Modifier.padding(bottom = 12.dp).semantics { heading() },
        )
        outlets.forEach { outlet ->
            PickerRow(outlet.name, "", "", outlet.id == selectedId, colors, outlet.id) { onSelect(outlet.id) }
        }
    }
}

private const val MAX_QUERY_LENGTH = 100
