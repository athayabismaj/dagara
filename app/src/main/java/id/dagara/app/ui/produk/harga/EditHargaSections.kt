package id.dagara.app.ui.produk.harga

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.costing.ProductMargin
import id.dagara.app.ui.dashboard.owner.ThousandSeparatorVisualTransformation
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.produk.ProdukIcons
import id.dagara.app.ui.produk.detail.ProdukTile
import id.dagara.app.ui.produk.produkTextStyle
import id.dagara.app.ui.produk.shared.ProdukFieldNote
import id.dagara.app.ui.produk.shared.ProdukFieldStyle
import id.dagara.app.ui.produk.shared.ProdukFormCard
import id.dagara.app.ui.produk.shared.ProdukFormField
import id.dagara.app.ui.produk.shared.ProdukSectionHeader
import id.dagara.app.ui.produk.shared.ProdukSegmented
import id.dagara.app.ui.produk.shared.marginText
import id.dagara.app.ui.produk.shared.priceNotes
import id.dagara.app.ui.theme.DagaraColorTokens

internal val moneyStyle = ProdukFieldStyle(prefix = "Rp", visualTransformation = ThousandSeparatorVisualTransformation)

/** Isian, hasil pemeriksaan, dan pratinjau yang dipakai kartu harga di Edit harga dan formulir produk. */
internal class EditHargaContent(
    val base: PriceBase,
    val form: PriceForm,
    val check: PriceFormCheck,
    val preview: PricePreview,
    val serverIssue: ServerIssue?,
    val costNote: String?,
    val enabled: Boolean,
    val isTablet: Boolean,
    /** Huruf besar di HP: kolom berdampingan disusun ke bawah. */
    val isStacked: Boolean,
    val colors: DagaraColorTokens,
    /** Awalan `testTag` layar yang memakainya. */
    val tag: String = "edit-harga",
    /** Harga kontraktor ditolak server. */
    val contractorError: String? = null,
    val onEdit: ((PriceForm) -> PriceForm) -> Unit,
)

@Composable
internal fun EditHargaIdentity(base: PriceBase, colors: DagaraColorTokens) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ProdukTile(photoUrl = base.photoUrl, isLarge = true, colors = colors)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = base.name,
                style = produkTextStyle(17.sp, 24.sp, FontWeight.Bold, colors.teks),
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = listOf(base.sku, base.category).filter(String::isNotBlank).joinToString(" · "),
                style = produkTextStyle(13.sp, 18.sp, color = colors.teksKedua),
            )
            Text(
                text = "Harga sekarang ${formatRupiahFull(base.currentPrice)} per ${base.unit}",
                style = produkTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                modifier = Modifier.testTag("edit-harga-sekarang"),
            )
        }
    }
}

@Composable
internal fun CostSection(content: EditHargaContent, historyEnabled: Boolean, onHistory: () -> Unit) = with(content) {
    Column {
        ProdukSectionHeader(
            title = "Modal",
            colors = colors,
            linkLabel = "Riwayat harga",
            linkEnabled = historyEnabled,
            linkTestTag = "$tag-riwayat",
            onLinkClick = onHistory,
        )
        ProdukFormCard(isTablet = isTablet, colors = colors) { CostFields(content) }
    }
}

/** Harga beli dan, bila diubah, alasannya. */
@Composable
internal fun CostFields(content: EditHargaContent) = with(content) {
    if (base.cost == null) {
        Text("Harga beli tidak tersedia untuk akun ini.", style = produkTextStyle(14.sp, 20.sp, color = colors.teksKedua))
    } else {
        ProdukFormField(
            label = "Harga beli (HPP) per ${base.unit}",
            value = form.cost,
            onValueChange = { typed -> onEdit { it.copy(cost = cleanMoney(typed)) } },
            colors = colors,
            testTag = "$tag-hpp",
            style = moneyStyle.copy(isLarge = true, placeholder = "Belum diisi"),
            enabled = enabled,
            error = costNote,
            helper = { ProdukFieldNote("Dipakai untuk menghitung margin dan nilai stok.", colors.teksKedua) },
        )
        if (isCostChanged(form, base)) {
            ProdukFormField(
                label = "Alasan mengubah harga beli",
                value = form.costReason,
                onValueChange = { typed -> onEdit { it.copy(costReason = typed.take(MAX_REASON)) } },
                colors = colors,
                testTag = "$tag-alasan",
                style = ProdukFieldStyle(
                    placeholder = "Misalnya nota supplier salah ketik",
                    singleLine = false,
                    keyboardType = KeyboardType.Text,
                ),
                enabled = enabled,
                helper = {
                    ProdukFieldNote(
                        "Laba pada nota lama tidak berubah. Harga beli baru dipakai untuk penjualan berikutnya.",
                        colors.teksKedua,
                    )
                },
            )
        }
    }
}

@Composable
internal fun SellingSection(content: EditHargaContent) = with(content) {
    Column {
        ProdukSectionHeader(title = "Harga jual", colors = colors)
        ProdukFormCard(isTablet = isTablet, colors = colors) { SellingFields(content) }
    }
}

/** Harga retail, kontraktor, diskon, dan hasilnya di kasir. */
@Composable
internal fun SellingFields(content: EditHargaContent) = with(content) {
    FieldPair(
        isStacked = isStacked,
        first = { modifier ->
            ProdukFormField(
                label = "Harga retail",
                value = form.retail,
                onValueChange = { typed -> onEdit { it.copy(retail = cleanMoney(typed)) } },
                colors = colors,
                testTag = "$tag-retail",
                modifier = modifier,
                style = moneyStyle,
                enabled = enabled,
                error = check.retail?.message,
                helper = { if (form.retailValue != null) MarginNote(preview.retail, colors) },
            )
        },
        second = { modifier ->
            ProdukFormField(
                label = "Harga kontraktor",
                value = form.contractor,
                onValueChange = { typed -> onEdit { it.copy(contractor = cleanMoney(typed)) } },
                colors = colors,
                testTag = "$tag-kontraktor",
                modifier = modifier,
                style = moneyStyle.copy(placeholder = "Opsional"),
                enabled = enabled,
                error = contractorError,
                helper = {
                    if (preview.contractor == null) ProdukFieldNote("Ikut harga retail", colors.teksKedua)
                    else MarginNote(preview.contractor, colors)
                },
            )
        },
    )
    DiscountFields(content)
    CashierResult(content)
}

@Composable
private fun DiscountFields(content: EditHargaContent) = with(content) {
    Column {
        Text(
            text = "Diskon katalog",
            style = produkTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teksKedua),
            modifier = Modifier.padding(bottom = 8.dp),
        )
        ProdukSegmented(
            options = DiscountKind.entries.map { it to it.label },
            selected = form.discountKind,
            enabled = enabled,
            colors = colors,
            testTag = "$tag-jenis-diskon",
            onSelect = { kind ->
                onEdit {
                    // Kembali ke jenis semula memulihkan nilainya; jenis lain mulai dari kosong.
                    val value = if (kind == base.form.discountKind) base.form.discountValue else ""
                    if (kind == it.discountKind) it else it.copy(discountKind = kind, discountValue = value)
                }
            },
        )
        val serverMessage = serverIssue?.takeIf { it.field == ServerIssueField.DISCOUNT }?.message
        if (form.discountKind != DiscountKind.NONE) {
            val isPercent = form.discountKind == DiscountKind.PERCENT
            ProdukFormField(
                label = if (isPercent) "Besar diskon" else "Potongan per ${base.unit}",
                value = form.discountValue,
                onValueChange = { typed ->
                    onEdit { it.copy(discountValue = if (isPercent) cleanDecimal(typed, maxDigits = 3) else cleanMoney(typed)) }
                },
                colors = colors,
                testTag = "$tag-diskon",
                modifier = Modifier.padding(top = 12.dp),
                style = if (isPercent) ProdukFieldStyle(suffix = "%", keyboardType = KeyboardType.Decimal) else moneyStyle,
                enabled = enabled,
                error = serverMessage ?: check.discount?.takeIf { !it.isMissing }?.message,
                helper = {
                    val notes = priceNotes(
                        hasDiscount = preview.hasDiscount,
                        hasContractor = form.contractorValue != null,
                        hasTiers = form.tiers.isNotEmpty(),
                    )
                    val text = check.discount?.message ?: notes.firstOrNull { preview.hasDiscount && it.startsWith("Diskon") }
                    if (text != null) ProdukFieldNote(text, colors.teksKedua)
                },
            )
        }
    }
}

/** Harga dan margin yang akan berlaku di kasir, termasuk diskon dan pajak. */
@Composable
private fun CashierResult(content: EditHargaContent) = with(content) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.disentuh)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("$tag-hasil"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Harga retail belum diisi: belum ada harga jual, jadi belum ada margin atau rugi.
        val hasPrice = form.retailValue != null
        val margin = preview.retail.asText().takeIf { hasPrice }
        val price = if (hasPrice) formatRupiahFull(preview.retail.effectivePrice) else "–"
        ResultRow("Harga di kasir", price, isLoss = false, colors)
        ResultRow(
            label = "Margin di kasir",
            value = margin?.text?.removePrefix("Margin ") ?: if (preview.retail.hasCost) "–" else "Isi harga beli",
            isLoss = margin?.isLoss == true,
            colors = colors,
        )
        if (hasPrice && preview.hasLoss) {
            Text(
                text = "Ada harga di bawah harga beli, jadi penjualannya rugi. Tetap bisa disimpan.",
                style = produkTextStyle(13.sp, 18.sp, FontWeight.Medium, colors.merah),
                modifier = Modifier.testTag("$tag-rugi"),
            )
        }
    }
}

@Composable
private fun ResultRow(label: String, value: String, isLoss: Boolean, colors: DagaraColorTokens) {
    Row(modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
        Text(
            text = label,
            style = produkTextStyle(14.sp, 20.sp, FontWeight.Medium, colors.teks),
            modifier = Modifier.weight(1f).padding(end = 12.dp),
        )
        Text(
            text = value,
            style = produkTextStyle(
                15.sp, 20.sp, FontWeight.Bold, if (isLoss) colors.merah else colors.teks, tabularNumbers = true,
            ),
        )
    }
}

@Composable
internal fun TierSection(content: EditHargaContent) = with(content) {
    Column {
        ProdukSectionHeader(
            title = "Harga grosir",
            colors = colors,
            note = if (form.tiers.isEmpty()) "Opsional" else "${form.tiers.size} tingkat",
        )
        ProdukFormCard(isTablet = isTablet, colors = colors) { TierList(content) }
    }
}

/** Penjelasan, tiap tingkat, dan tombol tambah. */
@Composable
internal fun TierList(content: EditHargaContent) = with(content) {
    val explanation = listOf("Harga lebih murah bila jumlah beli mencapai batas tingkat.") +
        priceNotes(false, form.contractorValue != null, form.tiers.isNotEmpty())
    Text(
        text = explanation.joinToString(" "),
        style = produkTextStyle(13.sp, 18.sp, color = colors.teksKedua),
    )
    form.tiers.forEachIndexed { index, tier ->
        key(tier.id) {
            HorizontalDivider(thickness = 1.dp, color = colors.garis)
            TierFields(content, index, tier)
        }
    }
    if (form.tiers.size < MAX_TIERS) {
        OutlinedButton(
            onClick = { onEdit(PriceForm::withNewTier) },
            enabled = enabled,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, colors.garisKolom),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("$tag-tambah-tingkat"),
        ) {
            Icon(ProdukIcons.Plus, contentDescription = null, tint = colors.teks, modifier = Modifier.size(18.dp))
            Text(
                text = "Tambah tingkat",
                style = produkTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks),
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    } else {
        Text("Paling banyak $MAX_TIERS tingkat.", style = produkTextStyle(13.sp, 18.sp, color = colors.teksKedua))
    }
}

@Composable
private fun TierFields(content: EditHargaContent, index: Int, tier: TierInput) = with(content) {
    val issue = check.tiers.getOrNull(index) ?: TierIssue()
    val number = index + 1
    fun fromServer(field: ServerIssueField) = serverIssue?.takeIf { it.field == field && it.tierIndex == index }?.message
    fun edit(change: (TierInput) -> TierInput) =
        onEdit { it.copy(tiers = it.tiers.map { row -> if (row.id == tier.id) change(row) else row }) }

    Column(modifier = Modifier.testTag("$tag-tingkat-$number")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Tingkat $number",
                style = produkTextStyle(14.sp, 20.sp, FontWeight.SemiBold, colors.teks),
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "Hapus",
                style = produkTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.merah)
                    .copy(textDecoration = TextDecoration.Underline),
                modifier = Modifier
                    .alpha(if (enabled) 1f else 0.5f)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        enabled = enabled,
                        role = Role.Button,
                    ) { onEdit { it.copy(tiers = it.tiers.filterNot { row -> row.id == tier.id }) } }
                    .semantics { contentDescription = "Hapus Tingkat $number" }
                    .heightIn(min = 48.dp)
                    .wrapContentHeight()
                    .padding(horizontal = 12.dp)
                    .testTag("$tag-hapus-tingkat-$number"),
            )
        }
        FieldPair(
            isStacked = isStacked,
            first = { modifier ->
                ProdukFormField(
                    label = "Mulai beli",
                    value = tier.minQty,
                    onValueChange = { typed -> edit { it.copy(minQty = cleanDecimal(typed)) } },
                    colors = colors,
                    testTag = "$tag-jumlah-$number",
                    modifier = modifier,
                    style = ProdukFieldStyle(suffix = base.unit, keyboardType = KeyboardType.Decimal),
                    enabled = enabled,
                    error = fromServer(ServerIssueField.TIER_MIN_QTY) ?: issue.minQty?.takeIf { !it.isMissing }?.message,
                )
            },
            second = { modifier ->
                ProdukFormField(
                    label = "Harga per ${base.unit}",
                    value = tier.price,
                    onValueChange = { typed -> edit { it.copy(price = cleanMoney(typed)) } },
                    colors = colors,
                    testTag = "$tag-grosir-$number",
                    modifier = modifier,
                    style = moneyStyle,
                    enabled = enabled,
                    error = fromServer(ServerIssueField.TIER_PRICE) ?: issue.price?.takeIf { !it.isMissing }?.message,
                )
            },
        )
        val margin = preview.tiers.getOrNull(index)
        if (margin != null) {
            val text = margin.asText()
            val saving = preview.savingOf(margin)
            val parts = listOfNotNull(text?.text, "hemat ${formatRupiahFull(saving)} per ${base.unit}".takeIf { saving > 0L })
            if (parts.isNotEmpty()) {
                ProdukFieldNote(
                    text = parts.joinToString(" · "),
                    color = if (text?.isLoss == true) colors.merah else colors.teksKedua,
                    modifier = Modifier.testTag("$tag-margin-tingkat-$number"),
                )
            }
        }
    }
}

@Composable
internal fun FieldPair(
    isStacked: Boolean,
    first: @Composable (Modifier) -> Unit,
    second: @Composable (Modifier) -> Unit,
) {
    if (isStacked) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            first(Modifier)
            second(Modifier)
        }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            first(Modifier.weight(1f))
            second(Modifier.weight(1f))
        }
    }
}

private fun ProductMargin.asText() = marginText(serverPercent, soldForNothing = hasCost && percent == null)

@Composable
private fun MarginNote(margin: ProductMargin, colors: DagaraColorTokens) {
    val text = margin.asText() ?: return
    ProdukFieldNote(text.text, if (text.isLoss) colors.merah else colors.teksKedua)
}
