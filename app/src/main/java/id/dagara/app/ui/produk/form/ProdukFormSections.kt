package id.dagara.app.ui.produk.form

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.local.checkout.MAX_UNIT_FACTOR_DECIMALS
import id.dagara.app.ui.common.NumberRule
import id.dagara.app.ui.keuangan.shared.ListCard
import id.dagara.app.ui.produk.harga.CostFields
import id.dagara.app.ui.produk.harga.EditHargaContent
import id.dagara.app.ui.produk.harga.FieldPair
import id.dagara.app.ui.produk.harga.SellingFields
import id.dagara.app.ui.produk.harga.TierList
import id.dagara.app.ui.produk.harga.moneyStyle
import id.dagara.app.ui.produk.harga.quantityStyle
import id.dagara.app.ui.produk.produkTextStyle
import id.dagara.app.ui.produk.shared.ProdukFieldNote
import id.dagara.app.ui.produk.shared.ProdukFieldStyle
import id.dagara.app.ui.produk.shared.ProdukFormCard
import id.dagara.app.ui.produk.shared.ProdukFormField
import id.dagara.app.ui.produk.shared.ProdukPickerField
import id.dagara.app.ui.produk.shared.ProdukSectionHeader
import id.dagara.app.ui.produk.shared.ProdukSwitchRow
import id.dagara.app.ui.produk.shared.ProdukTextLink
import id.dagara.app.ui.theme.DagaraColorTokens

/** Yang dipakai semua kartu formulir. */
internal class ProdukFormContent(
    val state: ProdukFormUiState,
    val form: ProdukForm,
    val actions: ProdukFormActions,
    val isTablet: Boolean,
    val isStacked: Boolean,
    val reduceMotion: Boolean,
    val colors: DagaraColorTokens,
    val asksOpeningStock: Boolean = true,
) {
    val enabled: Boolean get() = state.isEditable

    /** Kesalahan dari server lebih dulu; [local] hasil pemeriksaan di layar. */
    fun errorOf(field: FormField, local: Boolean = true): String? =
        state.issues.fields[field] ?: state.check.errors[field]?.takeIf { local }

    fun edit(change: (ProdukForm) -> ProdukForm) = actions.onEdit(change)
}

private val textStyle = ProdukFieldStyle(keyboardType = KeyboardType.Text)

@Composable
internal fun IdentitySection(content: ProdukFormContent) = with(content) {
    Column {
        ProdukSectionHeader(title = "Produk", colors = colors)
        ProdukFormCard(isTablet = isTablet, colors = colors) {
            ProdukFormField(
                label = "Nama produk",
                value = form.name,
                onValueChange = { typed -> edit { it.copy(name = cleanName(typed)) } },
                colors = colors,
                testTag = "produk-form-nama",
                style = textStyle.copy(placeholder = "Contoh: Semen Tiga Roda 50kg"),
                enabled = enabled,
                error = errorOf(FormField.NAME),
            )
            ProdukPickerField(
                label = "Kategori",
                value = form.category?.name,
                placeholder = "Pilih kategori",
                onClick = { actions.onPick(PickerKind.CATEGORY) },
                colors = colors,
                testTag = "produk-form-kategori",
                enabled = enabled,
                error = errorOf(FormField.CATEGORY),
                linkLabel = "Tambah baru",
                onLinkClick = { actions.onAddOption(PickerKind.CATEGORY) },
            )
            SkuField(content)
        }
    }
}

/**
 * Alat pemindai mengetik kodenya lalu menekan Enter. Enter ditelan di sini supaya tidak pindah ke tombol lain; menyimpan
 * hanya lewat tombol Simpan.
 */
@Composable
private fun SkuField(content: ProdukFormContent) = with(content) {
    val keyboard = LocalSoftwareKeyboardController.current
    Column {
        ProdukFormField(
            label = "SKU",
            value = form.sku,
            onValueChange = { typed -> edit { it.copy(sku = cleanSku(typed)) } },
            colors = colors,
            testTag = "produk-form-sku",
            style = textStyle.copy(placeholder = if (state.isNew) "Kosongkan untuk dibuat otomatis" else ""),
            enabled = enabled,
            error = errorOf(FormField.SKU),
            inputModifier = Modifier.onPreviewKeyEvent { it.key == Key.Enter || it.key == Key.NumPadEnter },
            onDone = { keyboard?.hide() },
            helper = { ProdukFieldNote("Dipakai untuk barcode dan pencarian di kasir.", colors.teksKedua) },
        )
        state.base?.form?.sku?.takeIf { it.isNotBlank() && it != form.sku.trim() }?.let { oldSku ->
            ProdukFieldNote(
                text = "Label barcode lama ($oldSku) tidak bisa dipindai lagi. Cetak dan tempel label baru setelah disimpan.",
                color = colors.teksPeringatan,
                modifier = Modifier
                    .semantics { liveRegion = LiveRegionMode.Polite }
                    .testTag("produk-form-sku-label-lama"),
                fontWeight = FontWeight.Medium,
            )
        }
        val inactive = state.issues.inactiveProduct
        if (inactive != null) {
            Row(modifier = Modifier.padding(top = 10.dp)) {
                ProdukTextLink("Buka produk", enabled, colors, "produk-form-buka-nonaktif") { actions.onOpenProduct(inactive.id) }
            }
        }
    }
}

@Composable
internal fun UnitSection(content: ProdukFormContent) = with(content) {
    val isLocked = state.base?.isUnitLocked == true
    Column {
        ProdukSectionHeader(title = "Satuan", colors = colors)
        ProdukFormCard(isTablet = isTablet, colors = colors) {
            ProdukPickerField(
                label = "Satuan dasar",
                value = form.unit?.label(),
                placeholder = "Pilih satuan",
                onClick = { actions.onPick(PickerKind.UNIT) },
                colors = colors,
                testTag = "produk-form-satuan",
                enabled = enabled && !isLocked,
                error = errorOf(FormField.UNIT),
                helper = {
                    ProdukFieldNote(
                        if (isLocked) UNIT_LOCKED_MESSAGE else "Stok dan harga dihitung per satuan ini.",
                        colors.teksKedua,
                    )
                },
            )
            ProdukSwitchRow(
                label = "Satuan kedua untuk grosir",
                hint = "Contoh: 1 palet berisi 500 pcs",
                checked = form.hasSecondUnit,
                enabled = enabled,
                reduceMotion = reduceMotion,
                colors = colors,
                testTag = "produk-form-satuan-kedua-sakelar",
                onChange = { on -> edit { it.copy(hasSecondUnit = on) } },
            )
            if (form.hasSecondUnit) SecondUnitFields(content)
        }
    }
}

@Composable
private fun SecondUnitFields(content: ProdukFormContent) = with(content) {
    FieldPair(
        isStacked = isStacked,
        first = { modifier ->
            ProdukPickerField(
                label = "Satuan kedua",
                value = form.secondUnit?.name,
                placeholder = "Pilih",
                onClick = { actions.onPick(PickerKind.SECOND_UNIT) },
                colors = colors,
                testTag = "produk-form-satuan-kedua",
                modifier = modifier,
                enabled = enabled,
                error = errorOf(FormField.SECOND_UNIT, local = form.secondUnit != null),
            )
        },
        second = { modifier ->
            ProdukFormField(
                label = "Isi per ${form.secondUnit?.name ?: "satuan kedua"}",
                value = form.secondFactor,
                onValueChange = { typed -> edit { it.copy(secondFactor = typed) } },
                colors = colors,
                testTag = "produk-form-isi",
                modifier = modifier,
                style = quantityStyle.copy(suffix = form.unitName, placeholder = "0", number = NumberRule(maxDigits = 6, maxDecimals = MAX_UNIT_FACTOR_DECIMALS)),
                enabled = enabled,
                error = errorOf(FormField.SECOND_FACTOR, local = form.secondFactor.isNotEmpty()),
            )
        },
    )
    storedSecondUnitProblem(form, state.base)?.let { problem ->
        ProdukFieldNote(problem, colors.teksPeringatan, Modifier.testTag("produk-form-isi-lama"))
    }
}

@Composable
internal fun PriceSection(content: ProdukFormContent, prices: EditHargaContent) = with(content) {
    Column {
        ProdukSectionHeader(title = "Harga", colors = colors, note = "per ${form.unitName}")
        ProdukFormCard(isTablet = isTablet, colors = colors) {
            if (state.isNew) InitialCostField(content) else CostFields(prices)
            if (form.price.costValue == 0L && form.price.retailValue != null && (state.isNew || prices.base.cost != null)) {
                Text(
                    text = "Tanpa harga beli, laba dan margin produk ini belum bisa dihitung. Tetap bisa disimpan.",
                    style = produkTextStyle(13.sp, 18.sp, FontWeight.Medium, colors.teksPeringatan),
                    modifier = Modifier.testTag("produk-form-tanpa-hpp"),
                )
            }
            SellingFields(prices)
            HorizontalDivider(thickness = 1.dp, color = colors.garis)
            if (state.isNew) NewProductTiers(content, prices) else ExistingTiers(content)
        }
    }
}

@Composable
private fun InitialCostField(content: ProdukFormContent) = with(content) {
    ProdukFormField(
        label = "Harga beli (HPP)",
        value = form.price.cost,
        onValueChange = { typed -> edit { it.copy(price = it.price.copy(cost = typed)) } },
        colors = colors,
        testTag = "produk-form-hpp",
        style = moneyStyle.copy(isLarge = true, placeholder = "Belum diisi"),
        enabled = enabled,
        error = errorOf(FormField.COST),
        helper = { ProdukFieldNote("Dipakai untuk menghitung margin dan nilai stok.", colors.teksKedua) },
    )
}

/** Grosir opsional: sebelum ada tingkat, hanya penjelasan dan tombol tambah. */
@Composable
private fun NewProductTiers(content: ProdukFormContent, prices: EditHargaContent) = with(content) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = "Harga grosir",
            style = produkTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks),
            modifier = Modifier.weight(1f),
        )
        Text(
            text = if (form.price.tiers.isEmpty()) "Opsional" else "${form.price.tiers.size} tingkat",
            style = produkTextStyle(13.sp, 18.sp, color = colors.teksKedua),
        )
    }
    TierList(prices)
}

/** Grosir yang sudah ada hanya diringkas; mengubahnya lewat Edit harga. */
@Composable
private fun ExistingTiers(content: ProdukFormContent) = with(content) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val count = form.price.tiers.size
            Text(
                text = if (count == 0) "Harga grosir: belum ada" else "Harga grosir: $count tingkat",
                style = produkTextStyle(14.sp, 20.sp, FontWeight.Medium, colors.teks),
                modifier = Modifier.weight(1f).testTag("produk-form-grosir"),
            )
            ProdukTextLink("Edit harga", enabled && state.isOnline, colors, "produk-form-edit-harga", actions.onEditPrice)
        }
        if (state.check.hasTierClash) {
            Text(
                text = "Harga retail harus di atas semua harga grosir. Naikkan harga retail, atau atur grosirnya di Edit harga. " +
                    "Isian di sini tetap ada.",
                style = produkTextStyle(13.sp, 18.sp, FontWeight.Medium, colors.merah),
                modifier = Modifier.testTag("produk-form-bentrok-grosir"),
            )
        }
    }
}

@Composable
internal fun StockSection(content: ProdukFormContent) = with(content) {
    val stockStyle = quantityStyle.copy(suffix = form.unitName, placeholder = "0", number = NumberRule(maxDigits = STOCK_DIGITS))
    Column {
        ProdukSectionHeader(title = "Stok", colors = colors)
        ProdukFormCard(isTablet = isTablet, colors = colors) {
            // Isian yang dipulihkan tetap ditampilkan supaya tidak ada stok awal yang terkirim diam-diam.
            if (state.isNew && (asksOpeningStock || form.openingStock.isNotEmpty())) {
                ProdukFormField(
                    label = "Stok awal",
                    value = form.openingStock,
                    onValueChange = { typed -> edit { it.copy(openingStock = typed) } },
                    colors = colors,
                    testTag = "produk-form-stok-awal",
                    style = stockStyle,
                    enabled = enabled,
                    error = errorOf(FormField.OPENING_STOCK),
                    helper = {
                        ProdukFieldNote("Opsional. Jumlah barang yang ada sekarang, dicatat dengan tanggal hari ini.", colors.teksKedua)
                    },
                )
            }
            ProdukFormField(
                label = "Stok minimum",
                value = form.minStock,
                onValueChange = { typed -> edit { it.copy(minStock = typed) } },
                colors = colors,
                testTag = "produk-form-stok-minimum",
                style = stockStyle,
                enabled = enabled,
                error = errorOf(FormField.MIN_STOCK),
                helper = { ProdukFieldNote("Masuk daftar Perlu restok bila stok sampai angka ini.", colors.teksKedua) },
            )
        }
    }
}

@Composable
internal fun ActiveSection(content: ProdukFormContent) = with(content) {
    ListCard(colors = colors) {
        ProdukSwitchRow(
            label = "Tampil di kasir",
            hint = if (form.isActive) "Matikan untuk menonaktifkan produk. Riwayatnya tetap tersimpan."
            else "Produk nonaktif. Nyalakan supaya bisa dijual lagi.",
            checked = form.isActive,
            enabled = enabled,
            reduceMotion = reduceMotion,
            colors = colors,
            testTag = "produk-form-aktif",
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            onChange = { on -> edit { it.copy(isActive = on) } },
        )
    }
}

private fun FormOption.label(): String =
    if (symbol.isBlank() || symbol.equals(name, ignoreCase = true)) name else "$name ($symbol)"
