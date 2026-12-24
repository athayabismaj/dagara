package id.dagara.app.ui.produk.label

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.printer.label.labelRupiah
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.shared.EmptyStateBlock
import id.dagara.app.ui.keuangan.shared.SheetIconButton
import id.dagara.app.ui.keuangan.shared.SkeletonCard
import id.dagara.app.ui.produk.ProdukIcons
import id.dagara.app.ui.produk.produkTextStyle
import id.dagara.app.ui.produk.shared.ProdukTextLink
import id.dagara.app.ui.produk.shared.cardSegment
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.transaksi.formatCountId

/** Langkah 1: mencari dan memilih produk. */
internal fun LazyListScope.chooseItems(
    state: LabelMassalState,
    actions: LabelMassalActions,
    reduceMotion: Boolean,
    colors: DagaraColorTokens,
) {
    if (state.isLoading) {
        item(key = "memuat") {
            Column(modifier = Modifier.testTag("label-massal-memuat")) {
                Text(
                    text = state.total?.let { "Memuat ${formatCountId(state.loaded.toLong())} dari ${formatCountId(it)} produk" } ?: "Memuat produk…",
                    style = produkTextStyle(13.sp, 18.sp, color = colors.teksKedua, tabularNumbers = true),
                    modifier = Modifier.padding(bottom = 12.dp),
                )
                SkeletonCard(count = 8, gutter = 0.dp, colors = colors, reduceMotion = reduceMotion)
            }
        }
        return
    }
    if (state.error != null) {
        item(key = "gagal") {
            EmptyStateBlock(
                ProdukIcons.Package, "Produk belum bisa dimuat", state.error, "Coba lagi", actions.onRetry, colors, "label-massal-coba-lagi",
            )
        }
        return
    }
    if (state.products.isEmpty()) {
        item(key = "kosong") {
            EmptyStateBlock(
                ProdukIcons.Package, "Belum ada produk aktif", "Label hanya untuk produk yang tampil di kasir.", null, null, colors,
            )
        }
        return
    }
    item(key = "cari") { SearchBox(state.query, colors, actions.onSearch) }
    item(key = "pilihan") { SelectionRow(state, actions, colors) }
    if (state.found.isEmpty()) {
        item(key = "tidak-cocok") {
            Text(
                text = "Tidak ada produk yang cocok.",
                style = produkTextStyle(14.sp, 20.sp, color = colors.teksKedua),
                modifier = Modifier.padding(vertical = 24.dp).testTag("label-massal-tidak-cocok"),
            )
        }
    }
    itemsIndexed(state.found, key = { _, product -> product.id }, contentType = { _, _ -> "produk" }) { index, product ->
        ChooseRow(
            product = product,
            price = state.store?.let(product::labelPrice)?.amount,
            isSelected = product.id in state.selectedIds,
            isFirst = index == 0,
            isLast = index == state.found.lastIndex,
            colors = colors,
            onToggle = { actions.onToggle(product.id) },
        )
    }
}

@Composable
private fun SearchBox(query: String, colors: DagaraColorTokens, onSearch: (String) -> Unit) {
    val keyboard = LocalSoftwareKeyboardController.current
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(colors.permukaan)
            .border(1.dp, colors.garisHeader, shape),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(KeuanganIcons.Search, contentDescription = null, tint = colors.teksKedua, modifier = Modifier.padding(start = 14.dp).size(20.dp))
        BasicTextField(
            value = query,
            onValueChange = onSearch,
            singleLine = true,
            textStyle = produkTextStyle(15.sp, 22.sp, FontWeight.Medium, colors.teks),
            cursorBrush = SolidColor(colors.fokus),
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp)
                .semantics { contentDescription = "Cari produk atau SKU" }
                .testTag("label-massal-cari"),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text("Cari produk atau SKU", style = produkTextStyle(15.sp, 22.sp, color = colors.teksContoh), maxLines = 1)
                    }
                    inner()
                }
            },
        )
        if (query.isNotEmpty()) {
            SheetIconButton(KeuanganIcons.Close, "Hapus pencarian", colors.teksKedua, colors, { onSearch("") }, "label-massal-hapus-cari")
        }
    }
}

@Composable
private fun SelectionRow(state: LabelMassalState, actions: LabelMassalActions, colors: DagaraColorTokens) = Row(
    modifier = Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 16.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
) {
    Text(
        text = buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = colors.teks)) { append(formatCountId(state.selected.size.toLong())) }
            append(" dari ${formatCountId(state.products.size.toLong())} produk dipilih")
        },
        style = produkTextStyle(13.sp, 18.sp, color = colors.teksKedua, tabularNumbers = true),
        modifier = Modifier.weight(1f).padding(start = 2.dp).testTag("label-massal-jumlah"),
    )
    val found = formatCountId(state.found.size.toLong())
    val offersClear = if (state.isSearching) state.isAllFoundSelected else state.selected.isNotEmpty()
    if (offersClear) {
        ProdukTextLink(if (state.isSearching) "Kosongkan hasil ($found)" else "Kosongkan", true, colors, "label-massal-kosongkan", actions.onClearFound)
    }
    val offersAll = if (state.isSearching) state.found.isNotEmpty() && !state.isAllFoundSelected else state.selected.isEmpty()
    if (offersAll) {
        ProdukTextLink(if (state.isSearching) "Pilih semua hasil ($found)" else "Pilih semua", true, colors, "label-massal-pilih-semua", actions.onSelectAllFound)
    }
}

@Composable
private fun ChooseRow(
    product: LabelProduct,
    price: Long?,
    isSelected: Boolean,
    isFirst: Boolean,
    isLast: Boolean,
    colors: DagaraColorTokens,
    onToggle: () -> Unit,
) = Row(
    modifier = Modifier
        .fillMaxWidth()
        .cardSegment(isFirst, isLast, colors.permukaan, colors.garis)
        .toggleable(value = isSelected, role = Role.Checkbox, onValueChange = { onToggle() })
        .heightIn(min = 60.dp)
        .padding(horizontal = 16.dp, vertical = 9.dp)
        .testTag("label-massal-baris-${product.id}"),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(14.dp),
) {
    CheckMark(isSelected, colors)
    ProductText(product, price, colors, Modifier.weight(1f))
}

@Composable
internal fun ProductText(product: LabelProduct, price: Long?, colors: DagaraColorTokens, modifier: Modifier = Modifier) = Column(modifier = modifier) {
    Text(
        text = product.name,
        style = produkTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks),
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
    Text(
        text = listOfNotNull(product.sku, price?.let(::labelRupiah)).joinToString(" · "),
        style = produkTextStyle(13.sp, 18.sp, color = colors.teksKedua, tabularNumbers = true),
    )
}

@Composable
private fun CheckMark(isSelected: Boolean, colors: DagaraColorTokens) {
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(shape)
            .background(if (isSelected) colors.tombolHijau else Color.Transparent)
            .border(if (isSelected) 0.dp else 1.5.dp, if (isSelected) Color.Transparent else colors.garisKolom, shape),
        contentAlignment = Alignment.Center,
    ) {
        if (isSelected) Icon(KeuanganIcons.Check, contentDescription = null, tint = colors.teksTombolHijau, modifier = Modifier.size(16.dp))
    }
}
