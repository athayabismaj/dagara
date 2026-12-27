package id.dagara.app.ui.kasir.kalkulator

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.barcode.withoutScannedCodes
import id.dagara.app.ui.common.numberMeaning
import id.dagara.app.ui.kasir.shared.KasirFieldNote
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.theme.DagaraColorTokens

@Composable
internal fun KalkulatorTabs(selected: KalkulatorTab, isTablet: Boolean, gutter: Dp, colors: DagaraColorTokens, onSelect: (KalkulatorTab) -> Unit) {
    Column(modifier = Modifier.background(colors.headerSidebarBilahBawah)) {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = gutter).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(if (isTablet) 32.dp else 0.dp)) {
            KalkulatorTab.entries.forEach { tab ->
                val isSelected = tab == selected
                Column(
                    modifier = (if (isTablet) Modifier.width(IntrinsicSize.Max) else Modifier.weight(1f))
                        .selectable(selected = isSelected, role = Role.Tab) { onSelect(tab) }
                        .testTag("kalkulator-tab-${tab.name}"),
                ) {
                    Box(modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp), contentAlignment = Alignment.Center) {
                        Text(
                            tab.label,
                            textAlign = TextAlign.Center,
                            style = berandaTextStyle(15.sp, 22.sp, FontWeight.SemiBold, if (isSelected) colors.teks else colors.teksKedua),
                        )
                    }
                    Box(
                        Modifier.fillMaxWidth().height(3.dp)
                            .background(if (isSelected) colors.hijau else Color.Transparent, RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)),
                    )
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = colors.garisHeader)
    }
}

/** Isian tab yang terbuka. */
@Composable
internal fun KalkulatorIsian(input: KalkulatorInput, colors: DagaraColorTokens, onChange: (KalkulatorInput) -> Unit) {
    val luas = "Luas ${input.luas.tampil()} m²"
    when (input.tab) {
        KalkulatorTab.KERAMIK -> {
            Bagian("Ukuran ruangan", colors, luas) {
                KartuUkuran(
                    colors,
                    Ukuran("Panjang", input.panjangRuangan, "m") { onChange(input.copy(panjangRuangan = it)) },
                    Ukuran("Lebar", input.lebarRuangan, "m") { onChange(input.copy(lebarRuangan = it)) },
                )
            }
            Bagian("Ukuran keramik / granit", colors) {
                Pilihan(
                    UkuranKeramik.entries, input.ukuranKeramik, "keramik", colors, { it.label }, { "${it.isiPerDus.tampil()} m²" },
                ) { onChange(input.copy(ukuranKeramik = it)) }
            }
            Bagian("Cadangan potongan", colors) {
                Pilihan(Cadangan.entries, input.cadangan, "cadangan", colors, { "${it.persen}%" }, { it.keterangan }) { onChange(input.copy(cadangan = it)) }
            }
        }
        KalkulatorTab.SEMEN -> {
            Bagian("Ukuran dinding", colors, luas) {
                KartuUkuran(
                    colors,
                    Ukuran("Panjang", input.panjangDinding, "m") { onChange(input.copy(panjangDinding = it)) },
                    Ukuran("Tinggi", input.tinggiDinding, "m") { onChange(input.copy(tinggiDinding = it)) },
                )
            }
            Bagian("Jenis pengerjaan", colors) {
                Pilihan(PekerjaanDinding.entries, input.pekerjaan, "pekerjaan", colors, { it.label }, { it.keterangan }, isStart = true) {
                    onChange(input.copy(pekerjaan = it))
                }
            }
        }
        KalkulatorTab.CAT -> {
            Bagian("Luas permukaan cat", colors, "Daya sebar ±10 m² per liter") {
                KartuUkuran(colors, Ukuran("Luas", input.luasCat, "m²") { onChange(input.copy(luasCat = it)) })
                Pilihan(LUAS_CAT_CEPAT, input.luasCat, "luas", colors, { "$it m²" }, { null }) { onChange(input.copy(luasCat = it)) }
            }
            Bagian("Jumlah lapisan", colors) {
                Pilihan(LapisanCat.entries, input.lapisan, "lapisan", colors, { "${it.jumlah} lapis" }, { it.keterangan }) { onChange(input.copy(lapisan = it)) }
            }
        }
    }
}

@Composable
private fun Bagian(judul: String, colors: DagaraColorTokens, keterangan: String? = null, isi: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(judul, style = berandaTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks), modifier = Modifier.weight(1f))
            if (keterangan != null) Text(keterangan, style = berandaTextStyle(13.sp, 22.sp, color = colors.teksKedua, tabularNumbers = true))
        }
        isi()
    }
}

private class Ukuran(val label: String, val nilai: String, val satuan: String, val onChange: (String) -> Unit)

/** Satu kartu berisi satu atau dua ukuran berdampingan. */
@Composable
private fun KartuUkuran(colors: DagaraColorTokens, vararg ukuran: Ukuran) {
    Surface(shape = KARTU, color = colors.permukaan, border = BorderStroke(1.dp, colors.garis)) {
        Row(modifier = Modifier.height(IntrinsicSize.Min)) {
            ukuran.forEachIndexed { index, item ->
                if (index > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(colors.garis))
                KolomUkuran(item, isLast = index == ukuran.lastIndex, colors, Modifier.weight(1f))
            }
        }
    }
    ukuran.forEach { item ->
        numberMeaning(item.nilai)?.let { KasirFieldNote(if (ukuran.size > 1) "${item.label}: $it" else it, "kalkulator-arti-${item.label}", colors) }
    }
}

@Composable
private fun KolomUkuran(item: Ukuran, isLast: Boolean, colors: DagaraColorTokens, modifier: Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val isFocused by interaction.collectIsFocusedAsState()
    val style = berandaTextStyle(22.sp, 30.sp, FontWeight.Bold, colors.teks, tabularNumbers = true)
    BasicTextField(
        value = item.nilai,
        onValueChange = { item.onChange(ketikUkuran(item.nilai, it)) },
        singleLine = true,
        interactionSource = interaction,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = if (isLast) ImeAction.Done else ImeAction.Next),
        cursorBrush = SolidColor(colors.fokus),
        textStyle = style,
        modifier = modifier
            .withoutScannedCodes(item.nilai) { _, sebelum -> item.onChange(sebelum) }
            .semantics { contentDescription = "${item.label} dalam ${if (item.satuan == "m") "meter" else "meter persegi"}" }
            .testTag("kalkulator-ukuran-${item.label}"),
        decorationBox = { inner ->
            Column(
                modifier = Modifier
                    .border(2.dp, if (isFocused) colors.fokus else Color.Transparent, KARTU)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Text(
                    item.label,
                    style = berandaTextStyle(13.sp, 20.sp, color = colors.teksKedua),
                    modifier = Modifier.clearAndSetSemantics {},
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.weight(1f)) {
                        if (item.nilai.isEmpty()) Text("0", style = style.copy(color = colors.teksContoh), modifier = Modifier.clearAndSetSemantics {})
                        inner()
                    }
                    Text(item.satuan, style = berandaTextStyle(15.sp, 22.sp, color = colors.teksKedua), modifier = Modifier.clearAndSetSemantics {})
                }
            }
        },
    )
}

@Composable
private fun <T> Pilihan(
    pilihan: List<T>,
    dipilih: T,
    testTag: String,
    colors: DagaraColorTokens,
    judul: (T) -> String,
    keterangan: (T) -> String?,
    isStart: Boolean = false,
    onPilih: (T) -> Unit,
) {
    Row(modifier = Modifier.height(IntrinsicSize.Min).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        pilihan.forEachIndexed { index, item ->
            val isSelected = item == dipilih
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .heightIn(min = 48.dp)
                    .clip(KARTU)
                    .background(colors.permukaan)
                    .border(if (isSelected) 2.dp else 1.dp, if (isSelected) colors.hijau else colors.garis, KARTU)
                    .selectable(selected = isSelected, role = Role.RadioButton) { onPilih(item) }
                    .padding(horizontal = if (isStart) 16.dp else 4.dp, vertical = 6.dp)
                    .testTag("kalkulator-$testTag-$index"),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = if (isStart) Alignment.Start else Alignment.CenterHorizontally,
            ) {
                Text(
                    judul(item),
                    textAlign = if (isStart) TextAlign.Start else TextAlign.Center,
                    style = berandaTextStyle(14.sp, 20.sp, FontWeight.SemiBold, if (isSelected) colors.hijau else colors.teks),
                )
                keterangan(item)?.let {
                    Text(
                        it,
                        textAlign = if (isStart) TextAlign.Start else TextAlign.Center,
                        style = berandaTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                    )
                }
            }
        }
    }
}

private val KARTU = RoundedCornerShape(14.dp)
