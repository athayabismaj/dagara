package id.dagara.app.ui.kasir.pelanggan

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.Customer
import id.dagara.app.ui.components.SkeletonBox
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.kasir.jual.KasirSheetTitle
import id.dagara.app.ui.kasir.keranjang.components.CustomerAvatar
import id.dagara.app.ui.kasir.keranjang.components.summaryText
import id.dagara.app.ui.kasir.shared.KasirFieldNote
import id.dagara.app.ui.kasir.shared.KasirOutlineButton
import id.dagara.app.ui.kasir.shared.KasirTextField
import id.dagara.app.ui.kasir.shared.PagedState
import id.dagara.app.ui.kasir.shared.isTabletWidth
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.shared.AdaptiveSheetContainer
import id.dagara.app.ui.keuangan.shared.SheetIconButton
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.rememberDagaraColors
import java.math.BigDecimal

/** Pilih pelanggan untuk pesanan ini. Kolom cari tetap di atas saat daftarnya digeser. */
@Composable
internal fun PilihPelangganSheet(
    list: PagedState<Customer>,
    selectedId: String?,
    query: String,
    onQueryChanged: (String) -> Unit,
    /** `null` = Pelanggan umum. */
    onSelect: (Customer?) -> Unit,
    onAddCustomer: () -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onDismiss: () -> Unit,
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    AdaptiveSheetContainer(isTablet = isTabletWidth(), fillHeight = true, colors = colors, onDismiss = onDismiss, testTag = "pelanggan") {
        Column(modifier = Modifier.weight(1f).imePadding().navigationBarsPadding()) {
            KasirSheetTitle("Pilih pelanggan", "pelanggan", onDismiss, colors)
            Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                KasirTextField(
                    value = query,
                    onValueChange = onQueryChanged,
                    placeholder = "Cari nama atau telepon",
                    testTag = "pelanggan-cari",
                    colors = colors,
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
                    leading = { Icon(OwnerIcons.Search, contentDescription = null, tint = colors.teksKedua, modifier = Modifier.size(20.dp)) },
                    trailing = if (query.isEmpty()) {
                        null
                    } else {
                        { SheetIconButton(OwnerIcons.CloseX, "Hapus kata cari", colors.teksKedua, colors, { onQueryChanged("") }, "pelanggan-cari-hapus") }
                    },
                )
                KasirOutlineButton("Tambah pelanggan", onAddCustomer, "pelanggan-tambah", colors, Modifier.fillMaxWidth(), icon = KeuanganIcons.Plus)
            }
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth().testTag("pelanggan-daftar"),
                contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item(key = "umum") {
                    CustomerRow(null, "Pelanggan umum", "Harga retail, tanpa data pelanggan", selectedId == null, colors) { onSelect(null) }
                }
                list.note?.let { text -> item(key = "catatan") { KasirFieldNote(text, "pelanggan-waktu-data", colors) } }
                when {
                    list.items.isNotEmpty() -> items(list.items, key = { it.id }) { customer ->
                        CustomerRow(customer, customer.name, customer.summaryText(), customer.id == selectedId, colors) { onSelect(customer) }
                    }
                    list.isLoading -> items(SKELETON_COUNT) {
                        SkeletonBox(modifier = Modifier.fillMaxWidth().heightIn(min = 62.dp), shape = RoundedCornerShape(12.dp))
                    }
                    list.error == null -> item(key = "kosong") {
                        Text(
                            if (query.isBlank()) "Belum ada pelanggan terdaftar." else "Tidak ada pelanggan yang cocok dengan \"${query.trim()}\".",
                            textAlign = TextAlign.Center,
                            style = berandaTextStyle(fontSize = 14.sp, lineHeight = 20.sp, color = colors.teksKedua),
                            modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp).testTag("pelanggan-kosong"),
                        )
                    }
                }
                list.error?.let { text ->
                    item(key = "gagal") {
                        Column(modifier = Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            KasirFieldNote(text, "pelanggan-gagal", colors, isError = true)
                            KasirOutlineButton("Coba lagi", onRetry, "pelanggan-coba", colors)
                        }
                    }
                }
                if (list.hasMore && list.error == null && list.items.isNotEmpty()) {
                    item(key = "berikutnya") {
                        LaunchedEffect(list.items.size, list.isLoading) { onLoadMore() }
                        Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = colors.tautan, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomerRow(customer: Customer?, name: String, detail: String, isSelected: Boolean, colors: DagaraColorTokens, onClick: () -> Unit) {
    Surface(
        selected = isSelected,
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = colors.permukaan,
        border = BorderStroke(if (isSelected) 2.dp else 1.dp, if (isSelected) colors.fokus else colors.garis),
        modifier = Modifier.fillMaxWidth().semantics { role = Role.RadioButton }.testTag("pelanggan-${customer?.id ?: "umum"}"),
    ) {
        Row(
            modifier = Modifier.heightIn(min = 60.dp).padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CustomerAvatar(customer, colors)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    name,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = berandaTextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, color = colors.teks),
                )
                Text(
                    detail,
                    style = berandaTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        color = if (customer?.isUnsent == true) colors.teksPeringatan else colors.teksKedua,
                        tabularNumbers = true,
                    ),
                )
            }
            if (isSelected) Icon(KeuanganIcons.Check, contentDescription = null, tint = colors.hijau, modifier = Modifier.size(20.dp))
        }
    }
}

private const val SKELETON_COUNT = 5

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun PilihPelangganPreview() {
    fun customer(id: String, name: String, isContractor: Boolean, isUnsent: Boolean = false) =
        Customer(id, name, "0812-5505-1005", null, isContractor, BigDecimal.ZERO, 0, true, "", "", isUnsent = isUnsent)
    DagaraTheme {
        PilihPelangganSheet(
            list = PagedState(
                listOf(customer("1", "Bu Ratna", false, isUnsent = true), customer("2", "CV Cipta Griya Sejahtera", true)),
                isLoading = false,
            ),
            selectedId = "2",
            query = "",
            onQueryChanged = {},
            onSelect = {},
            onAddCustomer = {},
            onRetry = {},
            onLoadMore = {},
            onDismiss = {},
        )
    }
}
