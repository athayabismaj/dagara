package id.dagara.app.ui.produk.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.shared.ListCard
import id.dagara.app.ui.barcode.scannedCodeIgnored
import id.dagara.app.ui.barcode.withoutScannedCodes
import id.dagara.app.ui.common.NumberRule
import id.dagara.app.ui.keuangan.shared.segmentPillStyle
import id.dagara.app.ui.produk.produkTextStyle
import id.dagara.app.ui.theme.DagaraColorTokens

/** Kartu isian: tepi 16 di HP dan 20 di tablet, jarak antarbagian 18. */
@Composable
internal fun ProdukFormCard(
    isTablet: Boolean,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) = ListCard(colors = colors, modifier = modifier) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(if (isTablet) 20.dp else 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        content = content,
    )
}

/** Bentuk kolom isian: [isLarge] = kolom angka utama setinggi 60. */
internal data class ProdukFieldStyle(
    val prefix: String? = null,
    val suffix: String? = null,
    val placeholder: String = "",
    val isLarge: Boolean = false,
    val singleLine: Boolean = true,
    val keyboardType: KeyboardType = KeyboardType.Number,
    val visualTransformation: VisualTransformation = VisualTransformation.None,
    /** Diisi untuk kolom angka: ketikan dan tempelan dibaca dengan satu aturan yang sama. */
    val number: NumberRule? = null,
)

/** Kolom isian berlabel; [error] merah menggantikan [helper] di bawahnya. */
@Composable
internal fun ProdukFormField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    colors: DagaraColorTokens,
    testTag: String,
    modifier: Modifier = Modifier,
    style: ProdukFieldStyle = ProdukFieldStyle(),
    enabled: Boolean = true,
    error: String? = null,
    /** Dipasang pada kolom ketikannya, misalnya untuk menangkap tombol alat pemindai. */
    inputModifier: Modifier = Modifier,
    /** Diisi bila tombol keyboard menyelesaikan isian, bukan pindah ke kolom berikutnya. */
    onDone: (() -> Unit)? = null,
    /** Barcode terpindai ke kolom angka ini dan sudah ditarik lagi. */
    onScanned: () -> Unit = {},
    /** Tautan di kanan label, mis. "Bayar penuh". */
    linkLabel: String? = null,
    onLinkClick: () -> Unit = {},
    helper: @Composable (() -> Unit)? = null,
) {
    // Penjelasan untuk isi kolom tertentu; hilang sendiri begitu isinya berubah.
    var refused by remember { mutableStateOf<Pair<String, String>?>(null) }
    val number = style.number
    val onType: (String) -> Unit = if (number == null) {
        onValueChange
    } else {
        { typed ->
            val read = number.type(value, typed)
            val isRefused = read.message != null && read.text == value
            refused = read.message?.let { read.text to it }
            if (!isRefused) onValueChange(read.text)
        }
    }
    val guarded = if (number == null) {
        inputModifier
    } else {
        Modifier.withoutScannedCodes(value) { code, before ->
            refused = before to scannedCodeIgnored(code)
            onValueChange(before)
            onScanned()
        }.then(inputModifier)
    }
    Column(modifier = modifier.fillMaxWidth()) {
        LabelRow(label, linkLabel, enabled, colors, testTag, onLinkClick)
        FieldBox(label, value, onType, colors, testTag, style, enabled, error, guarded, onDone)
        val reason = refused?.takeIf { it.first == value }?.second
        val meaning = number?.meaning(value)
        when {
            reason != null -> NumberNote(reason, colors.teksPeringatan, "$testTag-ditolak")
            error != null || meaning == null -> FieldFooter(error, helper, colors, testTag)
        }
        if (meaning != null) NumberNote(meaning, colors.teks, "$testTag-arti")
    }
}

@Composable
private fun NumberNote(text: String, color: Color, testTag: String) =
    ProdukFieldNote(text, color, Modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag(testTag), FontWeight.Medium)

@Composable
private fun ProdukFieldLabel(label: String, colors: DagaraColorTokens, modifier: Modifier = Modifier) = Text(
    text = label,
    style = produkTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teksKedua),
    modifier = modifier.padding(bottom = 8.dp),
)

@Composable
private fun LabelRow(
    label: String,
    linkLabel: String?,
    enabled: Boolean,
    colors: DagaraColorTokens,
    testTag: String,
    onLinkClick: () -> Unit,
) = Row {
    ProdukFieldLabel(label, colors, Modifier.weight(1f))
    if (linkLabel != null) ProdukTextLink(linkLabel, enabled, colors, "$testTag-tautan", onLinkClick)
}

@Composable
private fun FieldFooter(error: String?, helper: @Composable (() -> Unit)?, colors: DagaraColorTokens, testTag: String) {
    when {
        error != null -> ProdukFieldNote(error, colors.merah, Modifier.testTag("$testTag-salah"), FontWeight.Medium)
        helper != null -> helper()
    }
}

/** Kolom yang isinya dipilih dari daftar; bentuknya sama dengan [ProdukFormField]. */
@Composable
internal fun ProdukPickerField(
    label: String,
    value: String?,
    placeholder: String,
    onClick: () -> Unit,
    colors: DagaraColorTokens,
    testTag: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    error: String? = null,
    /** Tautan di kanan label, mis. "Tambah baru". */
    linkLabel: String? = null,
    onLinkClick: () -> Unit = {},
    helper: @Composable (() -> Unit)? = null,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        LabelRow(label, linkLabel, enabled, colors, testTag, onLinkClick)
        val shape = RoundedCornerShape(10.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(shape)
                .background(colors.disentuh)
                .border(if (error != null) 2.dp else 0.dp, if (error != null) colors.merah else Color.Transparent, shape)
                .clickable(enabled = enabled, role = Role.DropdownList, onClick = onClick)
                .semantics(mergeDescendants = true) {
                    contentDescription = label
                    if (error != null) error(error)
                }
                .padding(horizontal = 14.dp, vertical = 8.dp)
                .alpha(if (enabled) 1f else 0.6f)
                .testTag(testTag),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = value ?: placeholder,
                style = produkTextStyle(15.sp, 24.sp, FontWeight.Medium, colors.teks),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(KeuanganIcons.ChevronDown, contentDescription = null, tint = colors.teksKedua, modifier = Modifier.size(16.dp))
        }
        FieldFooter(error, helper, colors, testTag)
    }
}

/** Tautan kecil bergaris bawah; area sentuhnya 48 tanpa menambah tinggi baris. */
@Composable
internal fun ProdukTextLink(
    label: String,
    enabled: Boolean,
    colors: DagaraColorTokens,
    testTag: String,
    onClick: () -> Unit,
) = Text(
    text = label,
    style = produkTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teks).copy(textDecoration = TextDecoration.Underline),
    modifier = Modifier
        .height(18.dp)
        .requiredHeight(48.dp)
        .clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            enabled = enabled,
            role = Role.Button,
            onClick = onClick,
        )
        .wrapContentHeight()
        .padding(horizontal = 4.dp)
        .alpha(if (enabled) 1f else 0.5f)
        .testTag(testTag),
)

/** Keterangan kecil di bawah kolom isian. */
@Composable
internal fun ProdukFieldNote(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight = FontWeight.Normal,
) = Text(
    text = text,
    style = produkTextStyle(13.sp, 18.sp, fontWeight, color),
    modifier = modifier.padding(start = 2.dp, end = 2.dp, top = 6.dp),
)

@Composable
private fun FieldBox(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    colors: DagaraColorTokens,
    testTag: String,
    style: ProdukFieldStyle,
    enabled: Boolean,
    error: String?,
    inputModifier: Modifier,
    onDone: (() -> Unit)?,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val shape = RoundedCornerShape(if (style.isLarge) 12.dp else 10.dp)
    val isNumber = style.keyboardType != KeyboardType.Text
    val textStyle = when {
        style.isLarge -> produkTextStyle(26.sp, 34.sp, FontWeight.Bold, colors.teks, tabularNumbers = true)
        isNumber -> produkTextStyle(17.sp, 24.sp, FontWeight.SemiBold, colors.teks, tabularNumbers = true)
        else -> produkTextStyle(16.sp, 24.sp, FontWeight.Medium, colors.teks)
    }
    val unitStyle = if (style.isLarge) produkTextStyle(17.sp, 24.sp, color = colors.teksKedua)
    else produkTextStyle(15.sp, 22.sp, color = colors.teksKedua)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (style.isLarge) 60.dp else 48.dp)
            .clip(shape)
            .background(colors.disentuh)
            .border(
                width = if (error != null || focused) 2.dp else 0.dp,
                color = if (error != null) colors.merah else if (focused) colors.fokus else Color.Transparent,
                shape = shape,
            )
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .alpha(if (enabled) 1f else 0.6f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (style.prefix != null) Text(style.prefix, style = unitStyle, modifier = Modifier.padding(end = 10.dp))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = style.singleLine,
            interactionSource = interactionSource,
            keyboardOptions = KeyboardOptions(
                keyboardType = style.keyboardType,
                imeAction = when {
                    onDone != null -> ImeAction.Done
                    style.singleLine -> ImeAction.Next
                    else -> ImeAction.Default
                },
            ),
            keyboardActions = if (onDone != null) KeyboardActions(onDone = { onDone() }) else KeyboardActions.Default,
            visualTransformation = style.visualTransformation,
            textStyle = textStyle,
            cursorBrush = SolidColor(colors.fokus),
            modifier = Modifier
                .weight(1f)
                .then(inputModifier)
                .semantics {
                    contentDescription = label
                    if (error != null) error(error)
                }
                .testTag(testTag),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty() && style.placeholder.isNotEmpty()) {
                        Text(
                            text = style.placeholder,
                            style = produkTextStyle(if (style.isLarge) 17.sp else 15.sp, 24.sp, color = colors.teksContoh),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    inner()
                }
            },
        )
        if (style.suffix != null) {
            Text(
                text = style.suffix,
                style = unitStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}

/**
 * Pilihan satu dari beberapa, gaya pil Keuangan; area sentuh tiap pilihan 48. Bila tulisannya tidak muat
 * sebaris (layar sempit atau huruf besar), pilihan turun ke dua kolom, lalu satu kolom, tanpa dipotong.
 */
@Composable
internal fun <T> ProdukSegmented(
    options: List<Pair<T, String>>,
    selected: T,
    enabled: Boolean,
    colors: DagaraColorTokens,
    testTag: String,
    onSelect: (T) -> Unit,
) {
    val labelStyle = produkTextStyle(14.sp, 20.sp, FontWeight.SemiBold, colors.teksKedua)
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val columns = with(LocalDensity.current) {
            val widest = options.maxOfOrNull { (_, label) -> measurer.measure(label, labelStyle, maxLines = 1).size.width } ?: 0
            segmentColumns(
                available = constraints.maxWidth,
                widestOption = widest + (SegmentInset * 2 + SegmentTextGap * 2).roundToPx(),
                count = options.size,
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.disentuh)
                .alpha(if (enabled) 1f else 0.6f)
                .selectableGroup(),
        ) {
            options.withIndex().chunked(columns).forEach { row ->
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    row.forEach { (index, option) ->
                        val active = option.first == selected
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .selectable(
                                    selected = active,
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    enabled = enabled,
                                    role = Role.RadioButton,
                                    onClick = { onSelect(option.first) },
                                )
                                .padding(SegmentInset)
                                .segmentPillStyle(active = active, colors = colors)
                                .testTag("$testTag-$index"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = option.second,
                                style = if (active) labelStyle.copy(color = colors.teks) else labelStyle,
                                textAlign = TextAlign.Center,
                                maxLines = if (columns == 1) 2 else 1,
                            )
                        }
                    }
                    repeat(columns - row.size) { Spacer(modifier = Modifier.weight(1f)) }
                }
            }
        }
    }
}

private val SegmentInset = 3.dp
private val SegmentTextGap = 4.dp

/** Jumlah kolom terbanyak yang masih memuat pilihan terlebar: semua sebaris, dua, atau satu. */
internal fun segmentColumns(available: Int, widestOption: Int, count: Int): Int = when {
    count <= 1 || widestOption * count <= available -> count.coerceAtLeast(1)
    count > 2 && widestOption * 2 <= available -> 2
    else -> 1
}

/** Pemberitahuan di atas isian; [isWarning] kuning (belum pasti), selain itu merah (gagal). */
@Composable
internal fun ProdukNoticeCard(
    title: String,
    message: String,
    isWarning: Boolean,
    colors: DagaraColorTokens,
    testTag: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
) {
    val color = if (isWarning) colors.teksPeringatan else colors.merah
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (isWarning) colors.latarKuning else colors.latarMerah)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .testTag(testTag),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = if (isWarning) KeuanganIcons.Alert else KeuanganIcons.Info,
            contentDescription = null,
            tint = color,
            modifier = Modifier.padding(top = 1.dp).size(18.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = produkTextStyle(14.sp, 20.sp, FontWeight.SemiBold, color))
            Text(text = message, style = produkTextStyle(13.sp, 18.sp, color = color))
            if (actionLabel != null) {
                TextButton(onClick = onAction, modifier = Modifier.testTag("$testTag-aksi")) {
                    Text(text = actionLabel, style = produkTextStyle(14.sp, 20.sp, FontWeight.SemiBold, color))
                }
            }
        }
    }
}
