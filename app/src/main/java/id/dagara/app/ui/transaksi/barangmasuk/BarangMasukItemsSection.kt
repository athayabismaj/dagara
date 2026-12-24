package id.dagara.app.ui.transaksi.barangmasuk

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.produk.ProdukIcons
import id.dagara.app.ui.produk.harga.FieldPair
import id.dagara.app.ui.produk.harga.cleanDecimal
import id.dagara.app.ui.produk.harga.cleanMoney
import id.dagara.app.ui.produk.harga.decimal
import id.dagara.app.ui.produk.harga.moneyStyle
import id.dagara.app.ui.produk.produkTextStyle
import id.dagara.app.ui.produk.shared.ProdukFieldNote
import id.dagara.app.ui.produk.shared.ProdukFieldStyle
import id.dagara.app.ui.produk.shared.ProdukFormCard
import id.dagara.app.ui.produk.shared.ProdukFormField
import id.dagara.app.ui.produk.shared.ProdukPickerField
import id.dagara.app.ui.produk.shared.ProdukSectionHeader
import id.dagara.app.ui.produk.shared.ProdukSegmented
import id.dagara.app.ui.produk.shared.ProdukTextLink
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.transaksi.formatQtyClean

/** Enter dari alat pemindai atau papan ketik fisik tidak pindah ke tombol lain. */
internal fun Modifier.catchEnter(onEnter: () -> Unit): Modifier = onPreviewKeyEvent { event ->
    if (event.isEnter && event.type == KeyEventType.KeyDown) onEnter()
    event.isEnter
}

internal val KeyEvent.isEnter: Boolean get() = key == Key.Enter || key == Key.NumPadEnter

@Composable
internal fun ItemsSection(content: BarangMasukContent) = with(content) {
    val openPicker = { actions.picker.onOpen(PurchasePicker.PRODUCT) }
    Column {
        ProdukSectionHeader(
            title = "Barang",
            colors = colors,
            note = "${form.items.size} barang".takeIf { form.items.size > 1 },
        )
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (form.items.isEmpty()) {
                ProdukFormCard(isTablet = isTablet, colors = colors) {
                    ProdukPickerField(
                        label = "Produk",
                        value = null,
                        placeholder = "Pilih produk",
                        onClick = openPicker,
                        colors = colors,
                        testTag = "barang-masuk-produk",
                        enabled = enabled,
                        helper = { ProdukFieldNote("Atau pindai barcode-nya langsung.", colors.teksKedua) },
                    )
                }
            }
            form.items.forEach { item -> ItemCard(content, item) }
        }
        if (form.items.isNotEmpty()) {
            TextButton(onClick = openPicker, enabled = enabled, modifier = Modifier.testTag("barang-masuk-tambah-barang")) {
                Icon(ProdukIcons.Plus, contentDescription = null, tint = colors.teks, modifier = Modifier.size(18.dp))
                Text(
                    text = "Tambah barang",
                    style = produkTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks),
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
        ProdukFieldNote(
            "Dapat barang gratis? Bagi total nota ke semua barang, termasuk bonusnya. Selisih beberapa rupiah karena pembulatan itu wajar.",
            colors.teksKedua,
        )
    }
}

@Composable
private fun ItemCard(content: BarangMasukContent, item: ItemInput) = with(content) {
    val product = item.product
    val check = state.check.items[item.id] ?: ItemCheck()
    val unit = product.unitName(item.unit)
    val tag = "barang-masuk-${item.id}"
    ProdukFormCard(isTablet = isTablet, colors = colors, modifier = Modifier.testTag(tag)) {
        ItemTitle(content, item, check, tag)
        if (product.hasSecondUnit) UnitChoice(content, item, tag)
        FieldPair(
            isStacked = isStacked,
            first = { modifier ->
                ProdukFormField(
                    label = "Jumlah masuk",
                    value = item.quantity,
                    onValueChange = { typed -> actions.onEditItem(item.id) { it.copy(quantity = cleanDecimal(typed)) } },
                    colors = colors,
                    testTag = "$tag-jumlah",
                    modifier = modifier,
                    style = ProdukFieldStyle(suffix = unit, placeholder = "0", keyboardType = KeyboardType.Decimal),
                    enabled = enabled,
                    error = check.quantity.shown,
                    inputModifier = Modifier.catchEnter(onEnter),
                )
            },
            second = { modifier ->
                ProdukFormField(
                    label = "Harga per $unit",
                    value = item.price,
                    onValueChange = { typed -> actions.onEditItem(item.id) { it.copy(price = cleanMoney(typed)) } },
                    colors = colors,
                    testTag = "$tag-harga",
                    modifier = modifier,
                    style = moneyStyle.copy(placeholder = "0"),
                    enabled = enabled,
                    error = check.price.shown,
                    inputModifier = Modifier.catchEnter(onEnter),
                )
            },
        )
        item.amounts()?.let { ItemResult(it, item, state.estimates[item.id], colors, tag) }
        state.warnings[item.id]?.let { ItemWarnings(it, colors, tag) }
    }
}

@Composable
private fun ItemTitle(content: BarangMasukContent, item: ItemInput, check: ItemCheck, tag: String) = with(content) {
    val product = item.product
    Column {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = product.name,
                style = produkTextStyle(16.sp, 24.sp, FontWeight.Bold, colors.teks),
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            Box(Modifier.padding(top = 3.dp)) {
                ProdukTextLink("Hapus", enabled, colors, "$tag-hapus") { actions.onRemoveItem(item.id) }
            }
        }
        Text(
            text = productSummary(product, form.outletId),
            style = produkTextStyle(13.sp, 18.sp, color = colors.teksKedua, tabularNumbers = true),
            modifier = Modifier.padding(top = 2.dp).testTag("$tag-keterangan"),
        )
        item.old?.let { old ->
            Text(
                text = "Nota lama: ${old.quantity} ${old.unitName} × ${formatRupiahFull(old.price)}" +
                    if (old.isUnitGone) ". Satuannya sudah berubah, isi lagi jumlah dan harganya." else "",
                style = produkTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teks, tabularNumbers = true),
                modifier = Modifier.padding(top = 6.dp).testTag("$tag-nota-lama"),
            )
        }
        check.product.shown?.let { ProdukFieldNote(it, colors.merah, Modifier.testTag("$tag-salah"), FontWeight.Medium) }
    }
}

/** Mis. "ATP-005 · Atap & Seng · stok 9 lembar · HPP Rp 46.000"; stok outlet lain tidak ditampilkan. */
internal fun productSummary(product: FormProduct, outletId: String?): String {
    val isOtherOutlet = outletId != null && product.stockOutletId != null && outletId != product.stockOutletId
    val stock = product.stock?.toBigDecimalOrNull()?.takeUnless { isOtherOutlet }
    return listOfNotNull(
        product.sku.takeIf(String::isNotBlank),
        product.category.takeIf(String::isNotBlank),
        stock?.let { "stok ${formatQtyClean(it)} ${product.baseUnit}" },
        product.averageCost?.takeIf { it > 0L }?.let { "HPP ${formatRupiahFull(it)}" } ?: "HPP belum diisi",
    ).joinToString(" · ")
}

@Composable
private fun UnitChoice(content: BarangMasukContent, item: ItemInput, tag: String) = with(content) {
    val product = item.product
    Column {
        Text(
            text = "Satuan beli",
            style = produkTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teksKedua),
            modifier = Modifier.padding(bottom = 8.dp),
        )
        ProdukSegmented(
            options = BuyUnit.entries.map { it to product.unitName(it) },
            selected = item.unit,
            enabled = enabled,
            colors = colors,
            testTag = "$tag-satuan",
            onSelect = { unit -> actions.onEditItem(item.id) { it.copy(unit = unit) } },
        )
        ProdukFieldNote(
            "1 ${product.unitName(BuyUnit.SECOND)} = ${formatQtyClean(product.unitFactor(BuyUnit.SECOND))} ${product.baseUnit}",
            colors.teksKedua,
        )
    }
}

@Composable
private fun ItemResult(amounts: ItemAmounts, item: ItemInput, estimate: ItemEstimate?, colors: DagaraColorTokens, tag: String) {
    val base = item.product.baseUnit
    val style = produkTextStyle(13.sp, 20.sp, color = colors.teksKedua, tabularNumbers = true)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(colors.latar)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = emphasized("Subtotal ", formatRupiahFull(amounts.subtotal), "", colors),
            style = style,
            modifier = Modifier.testTag("$tag-subtotal"),
        )
        if (item.unit == BuyUnit.SECOND) {
            val quantity = item.quantity.decimal()?.let(::formatQtyClean).orEmpty()
            Text(
                text = "$quantity ${item.product.unitName(item.unit)} = ${formatQtyClean(amounts.baseQuantity)} $base · " +
                    "${formatRupiahFull(amounts.baseCost)} per $base",
                style = style,
                modifier = Modifier.testTag("$tag-konversi"),
            )
        }
        if (estimate != null) {
            Text(
                text = emphasized(
                    "Setelah disimpan: stok ${formatQtyClean(estimate.stockBefore)} → ",
                    "${formatQtyClean(estimate.stockAfter)} $base",
                    ", ${costChange(estimate)}",
                    colors,
                ),
                style = style,
                modifier = Modifier.testTag("$tag-perkiraan"),
            )
        }
    }
}

private fun costChange(estimate: ItemEstimate): String = when (estimate.costBefore) {
    null -> "HPP belum diisi → ${formatRupiahFull(estimate.costAfter)}"
    estimate.costAfter -> "HPP tetap ${formatRupiahFull(estimate.costAfter)}"
    else -> "HPP ${formatRupiahFull(estimate.costBefore)} → ${formatRupiahFull(estimate.costAfter)}"
}

private fun emphasized(before: String, strong: String, after: String, colors: DagaraColorTokens) = buildAnnotatedString {
    append(before)
    withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = colors.teks)) { append(strong) }
    append(after)
}

/** Kemungkinan salah ketik; tidak menghalangi simpan. */
@Composable
private fun ItemWarnings(messages: List<String>, colors: DagaraColorTokens, tag: String) = Row(
    modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(10.dp))
        .background(colors.latarKuning)
        .padding(horizontal = 14.dp, vertical = 12.dp)
        .testTag("$tag-peringatan"),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
) {
    Icon(
        KeuanganIcons.Alert,
        contentDescription = null,
        tint = colors.teksPeringatan,
        modifier = Modifier.padding(top = 1.dp).size(18.dp),
    )
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        messages.forEach { Text(it, style = produkTextStyle(13.sp, 18.sp, FontWeight.Medium, colors.teksPeringatan)) }
    }
}
