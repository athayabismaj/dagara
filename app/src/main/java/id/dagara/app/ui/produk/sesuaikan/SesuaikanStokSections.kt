package id.dagara.app.ui.produk.sesuaikan

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.keuangan.shared.DatePickModal
import id.dagara.app.ui.keuangan.shared.formatDateWithYear
import id.dagara.app.ui.produk.detail.ProdukTile
import id.dagara.app.ui.produk.harga.FieldIssue
import id.dagara.app.ui.produk.harga.cleanDecimal
import id.dagara.app.ui.produk.harga.cleanMoney
import id.dagara.app.ui.produk.harga.decimal
import id.dagara.app.ui.produk.harga.moneyStyle
import id.dagara.app.ui.produk.mutasi.signedQtyUnit
import id.dagara.app.ui.produk.produkTextStyle
import id.dagara.app.ui.produk.shared.OutletChoiceButton
import id.dagara.app.ui.produk.shared.ProdukFieldNote
import id.dagara.app.ui.produk.shared.ProdukFieldStyle
import id.dagara.app.ui.produk.shared.ProdukFormCard
import id.dagara.app.ui.produk.shared.ProdukFormField
import id.dagara.app.ui.produk.shared.ProdukPickerField
import id.dagara.app.ui.produk.shared.ProdukSectionHeader
import id.dagara.app.ui.produk.shared.ProdukSegmented
import id.dagara.app.ui.produk.shared.formatProdukQty
import id.dagara.app.ui.produk.shared.formatProdukQtyUnit
import id.dagara.app.ui.theme.DagaraColorTokens
import java.math.BigDecimal
import kotlin.math.abs

/** Yang dibutuhkan setiap bagian form. */
internal class SesuaikanStokContent(
    val state: SesuaikanStokUiState,
    val stock: StockBasis,
    val actions: SesuaikanStokActions,
    val isTablet: Boolean,
    /** HP sempit dengan huruf besar: pilihan jenis satu kolom. */
    val isNarrow: Boolean,
    val colors: DagaraColorTokens,
    val onNotesFocus: (Boolean) -> Unit,
) {
    val form: AdjustForm get() = state.form
    val enabled: Boolean get() = state.isEditable

    fun edit(change: (AdjustForm) -> AdjustForm) = actions.onEdit(change)
}

/** Yang belum diisi cukup disebut di bilah bawah; yang salah ditandai merah. */
private val FieldIssue?.shown: String? get() = this?.takeIf { !it.isMissing }?.message

@Composable
internal fun ProductHead(content: SesuaikanStokContent) = with(content) {
    val caption = produkTextStyle(13.sp, 18.sp, color = colors.teksKedua)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        ProdukTile(photoUrl = stock.photoUrl, isLarge = true, colors = colors)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stock.name,
                style = produkTextStyle(17.sp, 24.sp, FontWeight.Bold, colors.teks),
                modifier = Modifier.semantics { heading() }.testTag("sesuaikan-nama"),
            )
            Text(listOf(stock.sku, stock.category).filter(String::isNotBlank).joinToString(" · "), style = caption)
            when (val last = state.lastCount) {
                is LastCount.On -> "Terakhir dihitung ${formatDateWithYear(last.date)}"
                LastCount.Never -> "Belum pernah dihitung"
                LastCount.Unknown -> null
            }?.let { Text(it, style = caption, modifier = Modifier.testTag("sesuaikan-terakhir")) }
        }
    }
}

/** Pemilih produk dan outlet; juga dipakai saat belum ada barang yang dipilih. */
@Composable
internal fun ProductSection(
    state: SesuaikanStokUiState,
    actions: SesuaikanStokActions,
    isTablet: Boolean,
    colors: DagaraColorTokens,
) = Column {
    val canChange = !state.isSyncing && state.saved == null
    OutletChoiceButton(state.outlets, state.outletId, isTablet, "sesuaikan", colors, actions.onSelectOutlet)
    ProdukSectionHeader(title = "Produk", colors = colors)
    ProdukFormCard(isTablet = isTablet, colors = colors) {
        ProdukPickerField(
            label = if (state.stock == null) "Pilih produk" else "Ganti produk",
            value = state.stock?.name,
            placeholder = "Pilih produk",
            onClick = actions.picker.onOpen,
            colors = colors,
            testTag = "sesuaikan-produk",
            enabled = canChange,
            helper = {
                ProdukFieldNote(if (state.isFinding) "Mencari kode…" else "Atau pindai barcode-nya langsung.", colors.teksKedua)
            },
        )
    }
}

@Composable
internal fun TypeSection(content: SesuaikanStokContent) = with(content) {
    Column {
        ProdukSectionHeader(title = "Jenis penyesuaian", colors = colors)
        ProdukFormCard(isTablet = isTablet, colors = colors) {
            Column(modifier = Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AdjustType.entries.chunked(if (isTablet) 4 else if (isNarrow) 1 else 2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { type -> TypeOption(content, type, Modifier.weight(1f)) }
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.testTag("sesuaikan-jenis-keterangan")) {
                val note = produkTextStyle(13.sp, 18.sp, color = colors.teksKedua)
                Text(typeExplanation(form.type), style = note.copy(color = colors.teks))
                typeConsequence(form.type)?.let { Text(it, style = note) }
                if (!stock.hasHistory && form.type != AdjustType.OPENING) {
                    Text("Barang ini belum punya mutasi. Untuk stok pertamanya, pilih Saldo awal.", style = note)
                }
            }
            state.check.type?.let { ProdukFieldNote(it.message, colors.merah, Modifier.testTag("sesuaikan-jenis-salah"), FontWeight.Medium) }
        }
    }
}

@Composable
private fun TypeOption(content: SesuaikanStokContent, type: AdjustType, modifier: Modifier) = with(content) {
    val isSelected = form.type == type
    // Saldo awal hanya berlaku sebelum ada mutasi; bila sudah terpilih, alasannya tampil di bawah.
    val isAvailable = enabled && (type != AdjustType.OPENING || !stock.hasHistory || isSelected)
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = modifier
            .heightIn(min = 52.dp)
            .clip(shape)
            .border(if (isSelected) 2.dp else 1.dp, if (isSelected) colors.fokus else colors.garisKolom, shape)
            .selectable(selected = isSelected, enabled = isAvailable, role = Role.RadioButton) { edit { it.copy(type = type) } }
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .alpha(if (isAvailable) 1f else 0.5f)
            .testTag("sesuaikan-jenis-${type.name.lowercase()}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .border(2.dp, if (isSelected) colors.fokus else colors.garisKolom, CircleShape)
                .padding(if (isSelected) 5.dp else 0.dp)
                .background(if (isSelected) colors.fokus else Color.Transparent, CircleShape),
        )
        Text(
            text = type.label,
            style = produkTextStyle(15.sp, 20.sp, if (isSelected) FontWeight.SemiBold else FontWeight.Medium, colors.teks),
        )
    }
}

private fun quantityTitle(type: AdjustType) = when (type) {
    AdjustType.OPNAME -> "Hasil hitung fisik"
    AdjustType.CORRECTION -> "Jumlah yang benar"
    AdjustType.DAMAGE -> "Jumlah rusak atau retur"
    AdjustType.OPENING -> "Stok awal"
}

private fun quantityLabel(type: AdjustType) = when (type) {
    AdjustType.OPNAME, AdjustType.CORRECTION -> "Stok fisik"
    AdjustType.DAMAGE -> "Jumlah yang rusak atau diretur"
    AdjustType.OPENING -> "Stok awal"
}

@Composable
internal fun QuantitySection(content: SesuaikanStokContent) = with(content) {
    val focus = remember { FocusRequester() }
    // Barang baru terbuka: langsung bisa mengetik hasil hitungnya.
    LaunchedEffect(state.openCount) {
        if (state.openCount > 0 && enabled && form.quantity.isEmpty()) runCatching { focus.requestFocus() }
    }
    val unit = if (form.inSecondUnit) stock.secondUnit ?: stock.unit else stock.unit
    Column {
        ProdukSectionHeader(title = quantityTitle(form.type), colors = colors)
        ProdukFormCard(isTablet = isTablet, colors = colors) {
            SystemStock(content)
            if (stock.hasSecondUnit) UnitChoice(content)
            ProdukFormField(
                label = quantityLabel(form.type),
                value = form.quantity,
                onValueChange = { typed -> edit { it.copy(quantity = cleanDecimal(typed)) } },
                colors = colors,
                testTag = "sesuaikan-jumlah",
                style = ProdukFieldStyle(suffix = unit, placeholder = "0", isLarge = true, keyboardType = KeyboardType.Decimal),
                enabled = enabled,
                error = state.check.quantity.shown,
                inputModifier = Modifier.focusRequester(focus),
                helper = {
                    ProdukFieldNote(
                        when (form.type) {
                            AdjustType.OPNAME -> "Isi semua yang ada di gudang dan toko."
                            AdjustType.CORRECTION -> "Isi stok yang sebenarnya, bukan selisihnya."
                            AdjustType.DAMAGE -> "Isi yang rusak saja, bukan sisanya."
                            AdjustType.OPENING -> "Isi stok saat pertama kali memakai Dagara."
                        },
                        colors.teksKedua,
                    )
                },
            )
            state.result?.takeIf { state.check.quantity == null }?.let { ResultBox(content, it) }
            state.warning?.let { warning -> state.result?.let { WarningBox(warningText(warning, it), colors) } }
        }
    }
}

/** "Stok sistem 9 lembar, per 10.32." Barang yang dihitung sebelum layar ini terbuka bisa sudah terjual lagi. */
@Composable
private fun SystemStock(content: SesuaikanStokContent) = with(content) {
    Column(modifier = Modifier.testTag("sesuaikan-stok-sistem")) {
        Text(
            text = "Stok sistem ${formatProdukQtyUnit(stock.stock, stock.unit)}" +
                if (stock.takenAt.isNotEmpty()) ", per ${stock.takenAt}" else "",
            style = produkTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks, tabularNumbers = true),
        )
        val note = produkTextStyle(13.sp, 18.sp, color = colors.teksKedua, tabularNumbers = true)
        stock.lastMutation?.let { Text("Mutasi terakhir: $it", style = note) }
        if (form.type == AdjustType.OPNAME) Text("Mulai hitung setelah halaman ini terbuka.", style = note)
    }
}

@Composable
private fun UnitChoice(content: SesuaikanStokContent) = with(content) {
    val second = stock.secondUnit.orEmpty()
    Column {
        Text(
            text = "Satuan hitung",
            style = produkTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teksKedua),
            modifier = Modifier.padding(bottom = 8.dp),
        )
        ProdukSegmented(
            options = listOf(false to stock.unit, true to second),
            selected = form.inSecondUnit,
            enabled = enabled,
            colors = colors,
            testTag = "sesuaikan-satuan",
            onSelect = { isSecond -> edit { it.copy(inSecondUnit = isSecond) } },
        )
        stock.factor?.let { ProdukFieldNote("1 $second = ${formatProdukQtyUnit(it, stock.unit)}", colors.teksKedua) }
    }
}

@Composable
private fun ResultBox(content: SesuaikanStokContent, result: AdjustResult) = with(content) {
    val difference = result.difference
    val tone = when (difference.signum()) {
        1 -> colors.kuning
        -1 -> colors.merah
        else -> colors.teks
    }
    val value = result.value
    val rows = buildList {
        if (form.inSecondUnit && stock.hasSecondUnit) {
            val typed = form.quantity.decimal() ?: BigDecimal.ZERO
            val base = if (form.type.setsStock) result.after else difference.abs()
            add(ResultRow("Dihitung", "${formatProdukQtyUnit(typed, stock.secondUnit.orEmpty())} = ${formatProdukQtyUnit(base, stock.unit)}"))
        }
        add(ResultRow("Stok sistem", formatProdukQtyUnit(result.before, stock.unit)))
        add(
            ResultRow(
                if (form.type == AdjustType.DAMAGE) "Stok setelah dikurangi" else "Stok baru",
                formatProdukQtyUnit(result.after, stock.unit),
                tag = "sesuaikan-stok-baru",
            ),
        )
        add(ResultRow("Selisih", signedQtyUnit(difference, stock.unit), tone, isStrong = true, tag = "sesuaikan-selisih"))
        if (state.canSeeCost && difference.signum() != 0) {
            add(ResultRow("Nilai selisih", value?.let(::signedRupiah) ?: "Harga beli belum diisi", if (value == null) colors.teksKedua else tone))
        }
        if (state.canSeeCost) result.costAfter?.let { add(ResultRow("Harga beli rata-rata baru", formatRupiahFull(it))) }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.disentuh)
            .padding(horizontal = 14.dp, vertical = 4.dp)
            .testTag("sesuaikan-hasil"),
    ) {
        rows.forEachIndexed { index, row ->
            if (index > 0) HorizontalDivider(thickness = 1.dp, color = colors.garisKolom)
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = row.label,
                    style = produkTextStyle(
                        14.sp, 20.sp, if (row.isStrong) FontWeight.Bold else FontWeight.Normal, if (row.isStrong) colors.teks else colors.teksKedua,
                    ),
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = row.value,
                    style = produkTextStyle(14.sp, 20.sp, FontWeight.SemiBold, row.color ?: colors.teks, tabularNumbers = true),
                    textAlign = TextAlign.End,
                    modifier = Modifier.testTag(row.tag),
                )
            }
        }
    }
}

private class ResultRow(
    val label: String,
    val value: String,
    val color: Color? = null,
    val isStrong: Boolean = false,
    val tag: String = "",
)

private fun signedRupiah(value: Long): String = (if (value < 0) "−" else if (value > 0) "+" else "") + formatRupiahFull(abs(value))

/** Kemungkinan salah ketik; tidak menghalangi simpan. */
@Composable
private fun WarningBox(text: String, colors: DagaraColorTokens) = Row(
    modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(10.dp))
        .background(colors.latarKuning)
        .padding(horizontal = 14.dp, vertical = 12.dp)
        .testTag("sesuaikan-peringatan"),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
) {
    Icon(
        KeuanganIcons.Alert,
        contentDescription = null,
        tint = colors.teksPeringatan,
        modifier = Modifier.padding(top = 1.dp).size(18.dp),
    )
    Text(text, style = produkTextStyle(13.sp, 18.sp, FontWeight.Medium, colors.teksPeringatan))
}

/** Harga beli dan tanggal; hanya tampil bila berguna untuk isiannya. */
@Composable
internal fun CostSection(content: SesuaikanStokContent) = with(content) {
    val isOpening = form.type == AdjustType.OPENING
    // Tanpa hak melihat harga beli, server memakai harga beli yang tercatat. Saldo awal tetap memintanya.
    if (!form.showsCost(stock) || !(state.canSeeCost || isOpening)) return@with
    Column {
        ProdukSectionHeader(
            title = if (isOpening) "Harga beli dan tanggal" else "Harga beli",
            colors = colors,
            note = "Opsional".takeUnless { isOpening },
        )
        ProdukFormCard(isTablet = isTablet, colors = colors) {
            ProdukFormField(
                label = "Harga beli per ${stock.unit}",
                value = form.unitCost,
                onValueChange = { typed -> edit { it.copy(unitCost = cleanMoney(typed)) } },
                colors = colors,
                testTag = "sesuaikan-harga",
                style = moneyStyle.copy(placeholder = "0"),
                enabled = enabled,
                error = state.check.unitCost.shown,
                helper = {
                    val cost = stock.cost
                    ProdukFieldNote(
                        when {
                            isOpening -> "Dipakai untuk nilai stok dan margin."
                            cost != null -> "Kosongkan untuk memakai harga beli sekarang, ${formatRupiahFull(cost)}."
                            else -> "Harga beli barang ini belum diisi. Isi supaya nilai stok dan marginnya benar."
                        },
                        colors.teksKedua,
                    )
                },
            )
            if (isOpening) DateField(content)
        }
    }
}

@Composable
private fun DateField(content: SesuaikanStokContent) = with(content) {
    var picksDate by rememberSaveable { mutableStateOf(false) }
    val date = form.date.toDate()
    ProdukPickerField(
        label = "Tanggal saldo awal",
        value = date?.let { if (it == state.today) "Hari ini, ${formatDateWithYear(it)}" else formatDateWithYear(it) },
        placeholder = "Pilih tanggal",
        onClick = { picksDate = true },
        colors = colors,
        testTag = "sesuaikan-tanggal",
        enabled = enabled,
        error = state.check.date.shown,
    )
    if (picksDate && enabled) {
        DatePickModal(
            initialDate = date ?: state.today,
            maxDate = state.today,
            onDismiss = { picksDate = false },
            onConfirm = { picked ->
                picksDate = false
                edit { it.copy(date = picked.toString()) }
            },
        )
    }
}

@Composable
internal fun NotesSection(content: SesuaikanStokContent) = with(content) {
    val isReason = form.type == AdjustType.CORRECTION || form.type == AdjustType.DAMAGE
    Column {
        ProdukSectionHeader(
            title = if (isReason) "Alasan" else "Catatan",
            colors = colors,
            note = if (isReason) "Wajib diisi" else "Opsional",
        )
        ProdukFormCard(isTablet = isTablet, colors = colors) {
            ProdukFormField(
                label = if (isReason) "Alasan penyesuaian" else "Catatan penyesuaian",
                value = form.notes,
                onValueChange = { typed -> edit { it.copy(notes = typed) } },
                colors = colors,
                testTag = "sesuaikan-catatan",
                style = ProdukFieldStyle(
                    placeholder = when (form.type) {
                        AdjustType.OPNAME -> "Contoh: gudang belakang sudah dihitung"
                        AdjustType.CORRECTION -> "Contoh: salah input barang masuk"
                        AdjustType.DAMAGE -> "Contoh: pecah saat diturunkan"
                        AdjustType.OPENING -> "Contoh: stok awal"
                    },
                    singleLine = false,
                    keyboardType = KeyboardType.Text,
                ),
                enabled = enabled,
                inputModifier = Modifier.onFocusChanged { onNotesFocus(it.isFocused) },
            )
        }
    }
}
